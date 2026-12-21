"""Replay a pinned public VCDIFF release to recover signed APK bases for the next update."""
import argparse
import json
import re
import shutil
import tempfile
import urllib.parse
import urllib.request
from pathlib import Path

from scripts import release_graph
from scripts.delta_updates import sha256
from scripts.public_distribution import APPLICATION_ID, CERTIFICATE, PUBLIC_REPOSITORY


class _ReleaseRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, request, response, code, message, headers, target):
        uri = urllib.parse.urlsplit(target)
        if uri.scheme != 'https' or uri.netloc not in {
            'release-assets.githubusercontent.com', 'objects.githubusercontent.com',
        }:
            raise ValueError('Unexpected release graph redirect')
        return super().redirect_request(request, response, code, message, headers, target)


def _download_graph(version, digest, path):
    release_graph.version_parts(version)
    if not re.fullmatch(release_graph.HASH, digest):
        raise ValueError('Expected a SHA-256 pin for the published graph')
    url = release_graph.asset_url(PUBLIC_REPOSITORY, version, release_graph.VCDIFF_FILE_NAME)
    opener = urllib.request.build_opener(_ReleaseRedirect())
    with opener.open(url, timeout=60) as response:
        data = response.read(release_graph.MAX_BYTES + 1)
    if len(data) > release_graph.MAX_BYTES:
        raise ValueError('Release graph exceeds byte limit')
    path.write_bytes(data)
    if sha256(path) != digest:
        raise ValueError('Published release graph hash mismatch')
    graph = release_graph.load(path, PUBLIC_REPOSITORY, APPLICATION_ID, version)
    if graph['schema'] != 3:
        raise ValueError('Expected a VCDIFF release graph')
    return graph


def _complete_targets(graph):
    targets = [node for node in graph['packages'] if node['sha256'] in graph['targets']]
    if {node['abi'] for node in targets} != release_graph.ABIS or not all(node.get('url') for node in targets):
        raise ValueError('Expected a complete checkpoint with all architectures')
    return targets


def _restore_complete(graph, directory):
    directory.mkdir()
    for target in _complete_targets(graph):
        def verify(file, node):
            release_graph.verify_android(file, node, APPLICATION_ID, CERTIFICATE)
            release_graph.verify_capability(file, graph['schema'])

        # Use only the immutable, pinned complete asset. A cheaper patch chain must not substitute a base.
        release_graph.reconstruct(
            graph | {'packages': [target], 'targets': [target['sha256']], 'patches': []},
            target['sha256'], directory / release_graph.apk_name(target), directory,
            download=release_graph.fetch, verify=verify,
        )


def _checkpoint_replay(graph, targets):
    """Choose one complete checkpoint for CI even when per-ABI clients prefer different bases."""
    versions = {node['versionCode'] for node in graph['packages'] if node.get('url')}
    if len(versions) <= 1:
        return graph
    options = []
    for code in versions:
        # Restrict starting points only. Keep intermediate packages and the pinned graph intact.
        candidate = graph | {'packages': [
            node if node['versionCode'] == code or not node.get('url') else node | {'url': None}
            for node in graph['packages']
        ]}
        plans = [release_graph.route(candidate | {'targets': [target['sha256']]}, [target['abi']])
                 for target in targets]
        if all(plans):
            options.append((sum(plan['downloadBytes'] for plan in plans), code, candidate))
    if not options:
        raise ValueError('No single complete checkpoint reaches every target architecture')
    return min(options)[2]


def _restore_apks(graph, directory):
    nodes = {node['sha256']: node for node in graph['packages']}
    targets = [nodes[digest] for digest in graph['targets']]
    if {node['abi'] for node in targets} != release_graph.ABIS:
        raise ValueError('Expected a target for every APK architecture')
    replay = _checkpoint_replay(graph, targets)

    latest = directory / 'latest'
    checkpoint = directory / 'checkpoint'
    latest.mkdir()
    checkpoint.mkdir()
    bases = {}

    def verify(file, node):
        release_graph.verify_android(file, node, APPLICATION_ID, CERTIFICATE)
        # reconstruct verifies the downloaded checkpoint before applying the first patch.
        # Preserve its exact bytes now, even when the route has several intermediate APKs.
        if node['abi'] not in bases:
            if not node.get('url') or node['versionName'] == graph['versionName']:
                raise ValueError('Expected a complete checkpoint preceding the patch-only release')
            bases[node['abi']] = node['versionName']
            shutil.copyfile(file, checkpoint / release_graph.apk_name(node))

    for target in targets:
        plan = release_graph.reconstruct(
            replay, target['sha256'], latest / release_graph.apk_name(target), directory,
            download=release_graph.fetch, verify=verify,
        )
        print(f"Verified {target['abi']} from {plan['base']['versionName']} in {len(plan['steps'])} step(s)")
    if set(bases) != release_graph.ABIS or len(set(bases.values())) != 1:
        raise ValueError('Cold-client routes must share one complete checkpoint release')


def restore(version, digest, output, checkpoint_version=None, checkpoint_sha256=None):
    if (checkpoint_version is None) != (checkpoint_sha256 is None):
        raise ValueError('Both checkpoint version and digest are required')
    output = Path(output)
    if output.is_symlink() or (output.exists() and (not output.is_dir() or any(output.iterdir()))):
        raise ValueError('Expected an empty output directory')
    output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=output.parent) as temp:
        bundle = Path(temp) / 'bundle'
        bundle.mkdir()
        graph = _download_graph(version, digest, bundle / 'graph.json')
        if checkpoint_version is not None:
            # The latest preview and recommended builds can both be full checkpoints. Provide a direct
            # patch for each installation without requiring either channel to install the other one.
            stable = _download_graph(checkpoint_version, checkpoint_sha256, bundle / 'checkpoint.json')
            if stable['versionCode'] >= graph['versionCode']:
                raise ValueError('The additional checkpoint must be older than the previous release')
            _complete_targets(graph)
            merged = graph | {'packages': graph['packages'] + _complete_targets(stable)}
            release_graph.validate(merged, PUBLIC_REPOSITORY, APPLICATION_ID, version)
            _restore_complete(graph, bundle / 'latest')
            _restore_complete(stable, bundle / 'checkpoint')
            (bundle / 'graph.json').write_text(json.dumps(merged), encoding='utf-8')
        elif all(node.get('url') for node in graph['packages'] if node['sha256'] in graph['targets']):
            _restore_complete(graph, bundle / 'latest')
        else:
            _restore_apks(graph, bundle)
        # Do not expose a partial set of bases if any hash, signature, ABI or version fails.
        if output.exists():
            output.rmdir()
        bundle.rename(output)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--version', required=True)
    parser.add_argument('--sha256', required=True, type=str.lower)
    parser.add_argument('--checkpoint-version')
    parser.add_argument('--checkpoint-sha256', type=str.lower)
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    restore(args.version, args.sha256, args.output, args.checkpoint_version, args.checkpoint_sha256)
