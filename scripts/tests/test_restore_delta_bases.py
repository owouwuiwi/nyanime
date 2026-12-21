import hashlib
import io
import json
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from scripts import release_graph as graph, restore_delta_bases as bases


class RestoreDeltaBasesTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.output = Path(temp.name) / 'restored'
        self.assets = {}
        self.nodes = {}
        self.data = {
            'schema': 3, 'applicationId': bases.APPLICATION_ID, 'versionName': '1.0.0.3',
            'versionCode': 3, 'targets': [], 'packages': [], 'patches': [],
        }
        for abi in sorted(graph.ABIS):
            for code in (1, 2, 3):
                content = f'{abi}-synthetic-package-{code}'.encode()
                node = dict(abi=abi, versionCode=code, versionName=f'1.0.0.{code}',
                            sha256=hashlib.sha256(content).hexdigest(), size=len(content))
                self.nodes[abi, code] = node
                self.data['packages'].append(node)
                if code == 1:
                    node['url'] = graph.asset_url(bases.PUBLIC_REPOSITORY, node['versionName'], graph.apk_name(node))
                    self.assets[node['url']] = content
                else:
                    source = self.nodes[abi, code - 1]
                    name = graph.patch_name(source, node, 3)
                    url = graph.asset_url(bases.PUBLIC_REPOSITORY, node['versionName'], name)
                    delta = b'fixture:' + content
                    self.assets[url] = delta
                    self.data['patches'].append({
                        'from': source['sha256'], 'to': node['sha256'], 'url': url,
                        'size': len(delta), 'sha256': hashlib.sha256(delta).hexdigest(),
                    })
                if code == 3:
                    self.data['targets'].append(node['sha256'])

        def download(url, path, size):
            path.write_bytes(self.assets[url])

        def apply(source, delta, destination, size):
            destination.write_bytes(delta.read_bytes().removeprefix(b'fixture:'))

        self.opener = self.enterContext(patch('urllib.request.build_opener')).return_value
        self.fetch = self.enterContext(patch.object(graph, 'fetch', side_effect=download))
        self.verify = self.enterContext(patch.object(graph, 'verify_android'))
        self.enterContext(patch('scripts.vcdiff.apply_patch', side_effect=apply))

    def restore(self, digest=None, content=None):
        data = json.dumps(self.data).encode() if content is None else content
        self.opener.open.return_value = io.BytesIO(data)
        bases.restore(self.data['versionName'], digest or hashlib.sha256(data).hexdigest(), self.output)

    def complete(self, code):
        packages = []
        for abi in sorted(graph.ABIS):
            node = self.nodes[abi, code].copy()
            node['url'] = graph.asset_url(bases.PUBLIC_REPOSITORY, node['versionName'], graph.apk_name(node))
            self.assets[node['url']] = f'{abi}-synthetic-package-{code}'.encode()
            packages.append(node)
        return json.dumps(self.data | {
            'versionName': f'1.0.0.{code}', 'versionCode': code, 'packages': packages,
            'targets': [node['sha256'] for node in packages], 'patches': [],
        }).encode()

    def restore_pair(self, latest, stable):
        self.opener.open.side_effect = [io.BytesIO(latest), io.BytesIO(stable)]
        bases.restore('1.0.0.3', hashlib.sha256(latest).hexdigest(), self.output,
                      '1.0.0.2', hashlib.sha256(stable).hexdigest())

    @patch.object(graph, 'verify_capability')
    def test_first_patch_after_two_full_releases_keeps_both_signed_bases(self, marker):
        latest, stable = self.complete(3), self.complete(2)
        self.restore_pair(latest, stable)
        restored = graph.load(self.output / 'graph.json', bases.PUBLIC_REPOSITORY, bases.APPLICATION_ID, '1.0.0.3')
        self.assertEqual(len(restored['packages']), 2 * len(graph.ABIS))
        self.assertEqual(restored['targets'], json.loads(latest)['targets'])
        self.assertEqual(self.verify.call_count, 2 * len(graph.ABIS))
        self.assertEqual(marker.call_count, self.verify.call_count)
        for folder, code in [('checkpoint', 2), ('latest', 3)]:
            for abi in graph.ABIS:
                node = self.nodes[abi, code]
                self.assertEqual(node['sha256'], graph.sha256(self.output / folder / graph.apk_name(node)))

    def prepare_pair(self, omitted=None, folders=('latest', 'checkpoint')):
        with patch.object(graph, 'verify_capability'):
            self.restore_pair(self.complete(3), self.complete(2))
        previous = json.loads((self.output / 'graph.json').read_bytes())
        directory = self.output.parent / 'next'
        directory.mkdir()
        for abi in graph.ABIS:
            (directory / graph.apk_name(dict(abi=abi, versionName='1.0.0.4'))).write_bytes(f'{abi}-target'.encode())

        def create(source, target, delta):
            if source.name == omitted:
                return False
            # One ABI prefers the newest complete release, the other four prefer the older one.
            expensive = ('arm64-v8a' in source.name) == ('1.0.0.2-' in source.name)
            delta.write_bytes(source.read_bytes() + b':' + target.read_bytes() + b':' + b'x' * (10 if expensive else 0))
            return True

        with patch('scripts.vcdiff.create_patch', side_effect=create):
            result = graph.prepare(directory, '1.0.0.4', 4, bases.APPLICATION_ID, bases.PUBLIC_REPOSITORY,
                                   previous, patch_only=True, schema=3,
                                   vcdiff_bases=[self.output / folder for folder in folders])
        for edge in result['patches']:
            self.assets[edge['url']] = (directory / edge['url'].rsplit('/', 1)[-1]).read_bytes()
        return result

    def test_patch_after_two_checkpoints_requires_every_direct_edge_even_when_reachable(self):
        omitted = graph.apk_name(self.nodes['x86', 2])
        with self.assertRaisesRegex(ValueError, 'direct VCDIFF.*1[.]0[.]0[.]2.*x86'):
            self.prepare_pair(omitted=omitted)
        self.assertFalse((self.output.parent / 'next' / graph.VCDIFF_FILE_NAME).exists())

    def test_patch_after_two_checkpoints_rejects_an_entire_missing_base_directory(self):
        with self.assertRaisesRegex(ValueError, 'direct VCDIFF'):
            self.prepare_pair(folders=('latest',))

    def test_existing_graph_can_be_valid_for_clients_but_lack_a_common_checkpoint_for_ci(self):
        result = self.prepare_pair()
        # A previously published graph can retain just the cheapest path to each ABI.
        result['patches'] = [
            graph.route(result | {'targets': [node['sha256']]}, [node['abi']])['steps'][0]
            for node in result['packages'] if node['sha256'] in result['targets']
        ]
        graph.validate(result, bases.PUBLIC_REPOSITORY, bases.APPLICATION_ID, result['versionName'])
        self.fetch.reset_mock()
        self.opener.open.side_effect = None
        self.output = self.output.parent / 'following'
        self.data = result
        with self.assertRaisesRegex(ValueError, 'No single complete checkpoint'):
            self.restore()
        self.fetch.assert_not_called()
        self.assertFalse(self.output.exists())

    def test_mixed_cheapest_routes_keep_all_direct_updates_and_restore_one_complete_checkpoint(self):
        result = self.prepare_pair()
        self.assertEqual(2 * len(graph.ABIS), len(result['patches']))
        for node in result['packages']:
            if node['sha256'] not in result['targets']:
                continue
            abi = node['abi']
            cold = graph.route(result | {'targets': [node['sha256']]}, [abi])
            self.assertEqual(3 if abi == 'arm64-v8a' else 2, cold['base']['versionCode'])
            for code in (2, 3):
                source = self.nodes[abi, code]['sha256']
                route = graph.route(result, [abi], available={source})
                self.assertEqual(source, route['base']['sha256'])
                self.assertEqual(1, len(route['steps']))
                self.assertEqual(node['sha256'], route['steps'][0]['to'])

        def apply(source, delta, destination, size):
            reference, target, _ = delta.read_bytes().split(b':')
            self.assertEqual(source.read_bytes(), reference)
            destination.write_bytes(target)

        self.fetch.reset_mock()
        self.verify.reset_mock()
        self.opener.open.side_effect = None
        self.output = self.output.parent / 'following'
        self.data = result
        with patch('scripts.vcdiff.apply_patch', side_effect=apply):
            self.restore()
        self.assertEqual(result, json.loads((self.output / 'graph.json').read_bytes()))
        self.assertEqual(2 * len(graph.ABIS), self.fetch.call_count)
        self.assertEqual(2 * len(graph.ABIS), self.verify.call_count)
        for abi in graph.ABIS:
            node = self.nodes[abi, 2]
            self.assertEqual(node['sha256'], graph.sha256(self.output / 'checkpoint' / graph.apk_name(node)))
            target = graph.apk_name(dict(abi=abi, versionName=result['versionName']))
            self.assertEqual(f'{abi}-target'.encode(), (self.output / 'latest' / target).read_bytes())

    @patch.object(graph, 'verify_capability')
    def test_single_complete_predecessor_is_not_downloaded_or_patched_twice(self, marker):
        self.restore(content=self.complete(3))
        self.assertFalse((self.output / 'checkpoint').exists())
        self.assertEqual(self.verify.call_count, len(graph.ABIS))
        self.assertEqual(marker.call_count, self.verify.call_count)
        self.assertEqual(self.fetch.call_count, len(graph.ABIS))

    def test_incomplete_or_unpinned_alternate_base_never_yields_a_bundle(self):
        with self.assertRaisesRegex(ValueError, 'version and digest'):
            bases.restore('1.0.0.3', '0' * 64, self.output, '1.0.0.2')
        old = json.loads(self.complete(2))
        old['targets'].pop()
        with self.assertRaisesRegex(ValueError, 'architectures'):
            self.restore_pair(self.complete(3), json.dumps(old).encode())
        self.fetch.assert_not_called()
        self.assertFalse(self.output.exists())

    @patch.object(graph, 'verify_capability', side_effect=ValueError('missing marker'))
    def test_invalid_checkpoint_capability_blocks_direct_patch(self, marker):
        with self.assertRaisesRegex(ValueError, 'missing marker'):
            self.restore_pair(self.complete(3), self.complete(2))
        self.assertFalse(self.output.exists())

    def test_exact_complete_sets_are_verified_without_refetching_checkpoints(self):
        self.output.mkdir()
        self.restore()
        self.opener.open.assert_called_once_with(
            'https://github.com/owouwuiwi/nyanime/releases/download/v1.0.0.3/Nyanime-Release-v3.json',
            timeout=60,
        )
        self.assertEqual(json.dumps(self.data).encode(), (self.output / 'graph.json').read_bytes())
        self.assertCountEqual(self.assets.keys(), [call.args[0] for call in self.fetch.call_args_list])
        self.assertEqual(self.data['packages'], [call.args[1] for call in self.verify.call_args_list])
        for call in self.verify.call_args_list:
            self.assertEqual((bases.APPLICATION_ID, bases.CERTIFICATE), call.args[2:])
        for folder, code in [('checkpoint', 1), ('latest', 3)]:
            directory = self.output / folder
            self.assertEqual(len(graph.ABIS), len(list(directory.iterdir())))
            for abi in graph.ABIS:
                node = self.nodes[abi, code]
                self.assertEqual(node['sha256'], graph.sha256(directory / graph.apk_name(node)))

    def test_missing_abi_bad_hash_and_oversized_graph_fail_before_any_apk_download(self):
        with self.assertRaisesRegex(ValueError, 'hash mismatch'):
            self.restore(digest='0' * 64)
        with self.assertRaisesRegex(ValueError, 'byte limit'):
            self.restore(content=b' ' * (graph.MAX_BYTES + 1))
        self.data['targets'].pop()
        with self.assertRaisesRegex(ValueError, 'architecture'):
            self.restore()
        self.fetch.assert_not_called()
        self.assertFalse(self.output.exists())

    def test_redirects_and_graph_asset_urls_are_restricted(self):
        for url in ('http://release-assets.githubusercontent.com/payload', 'https://github.com.evil.test/',
                    'https://user@objects.githubusercontent.com/'):
            with self.assertRaisesRegex(ValueError, 'redirect'):
                bases._ReleaseRedirect().redirect_request(None, None, 302, '', {}, url)
        self.data['patches'][0]['url'] = 'https://other.invalid/example.vcdiff'
        with self.assertRaisesRegex(ValueError, 'untrusted'):
            self.restore()
        self.fetch.assert_not_called()

    def test_signature_failure_and_modified_patch_leave_no_partial_set(self):
        self.verify.side_effect = [None] * 14 + [ValueError('bad signature')]
        with self.assertRaisesRegex(ValueError, 'bad signature'):
            self.restore()
        self.assertFalse(self.output.exists())
        self.verify.side_effect = None
        self.assets[self.data['patches'][0]['url']] = b'bad patch'
        with self.assertRaisesRegex(ValueError, 'Patch replay hash mismatch'):
            self.restore()
        self.assertFalse(self.output.exists())

    def test_nonempty_output_is_never_reused_or_overwritten(self):
        self.output.mkdir()
        marker = self.output / 'existing'
        marker.write_bytes(b'keep')
        with self.assertRaisesRegex(ValueError, 'empty output'):
            self.restore()
        self.assertEqual(b'keep', marker.read_bytes())
        self.opener.open.assert_not_called()


if __name__ == '__main__':
    unittest.main()
