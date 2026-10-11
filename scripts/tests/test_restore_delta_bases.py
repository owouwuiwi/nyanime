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
