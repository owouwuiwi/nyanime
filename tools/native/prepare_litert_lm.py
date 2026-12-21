#!/usr/bin/env python3
"""Package the reviewable LiteRT-LM source and the exact Android AAR notices.

Inputs are offline files. See tools/native/README.md for their pinned origins.
This archive documents a permissively licensed upstream Maven binary, without
claiming a byte-identical rebuild of that binary from the public source tree.
"""
import argparse
import gzip
import hashlib
import io
from pathlib import Path, PurePosixPath
import tarfile
import zipfile

REVISION = '7a03724cece417f1724c923b3d527b4319730841'
SOURCE_SHA256 = '3317c6786fd2d164817a38bdc6a54e4b6a565a27b44cb3a40eada545406623df'
AAR_SHA256 = '341f66349ac962e0b6733b8da419b045a4834fca2f7db0bd13e049ce1cfcca72'
PACKAGE = 'Nyanime-Native-0.89.0.0-litert-lm.tar.gz'
SOURCES = {'.c', '.cc', '.cpp', '.h', '.hpp', '.kt', '.java', '.proto', '.fbs',
           '.bzl', '.bazel', '.bazelrc', '.bazelversion', '.lds', '.inc', '.patch'}


def check(path, expected):
    with path.open('rb') as stream:
        if hashlib.file_digest(stream, 'sha256').hexdigest() != expected:
            raise ValueError(f'Unexpected SHA-256 for {path.name}')


def include(path):
    if path.parts[0] in {'prebuilt', 'docs', 'samples'} or 'testdata' in path.parts:
        return False
    return (path.suffix in SOURCES or path.name in {'BUILD', 'WORKSPACE', '.bazelrc', '.bazelversion'}
            or path.name.startswith(('LICENSE', 'NOTICE', 'COPYING'))
            or str(path) in {'README.md', 'kotlin/README.md'})


def prepare(upstream, aar, root):
    check(upstream, SOURCE_SHA256)
    check(aar, AAR_SHA256)
    files = {}
    with tarfile.open(upstream, 'r|gz') as archive:
        for entry in archive:
            if not entry.isfile():
                continue
            path = PurePosixPath(entry.name).relative_to('LiteRT-LM-' + REVISION)
            if '..' in path.parts or str(path) in files:
                raise ValueError('Unsafe or duplicate path')
            if include(path):
                files[str(path)] = archive.extractfile(entry).read()
    assert 'LICENSE' in files and 'kotlin/java/com/google/ai/edge/litertlm/jni/litertlm.cc' in files
    with zipfile.ZipFile(aar) as package:
        for name in ('LICENSE', 'THIRD_PARTY_NOTICE.txt'):
            files['aar/' + name] = package.read(name)
    target = root / 'vendor/native' / PACKAGE
    target.parent.mkdir(parents=True, exist_ok=True)
    with target.open('wb') as output, gzip.GzipFile(
            filename='', mode='wb', fileobj=output, mtime=0, compresslevel=9) as compressed:
        with tarfile.open(mode='w', fileobj=compressed, format=tarfile.PAX_FORMAT) as archive:
            for path, content in sorted(files.items()):
                entry = tarfile.TarInfo('litert-lm-0.19.1/' + path)
                entry.size = len(content)
                archive.addfile(entry, io.BytesIO(content))
    licenses = root / 'app/src/main/assets/licenses/native'
    licenses.mkdir(parents=True, exist_ok=True)
    (licenses / 'litert-lm-LICENSE.txt').write_bytes(files['aar/LICENSE'])
    (licenses / 'litert-lm-NOTICE.txt').write_bytes(files['aar/THIRD_PARTY_NOTICE.txt'])
    print(f'{len(files)} source and attribution files · {hashlib.sha256(target.read_bytes()).hexdigest()}')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('upstream', type=Path)
    parser.add_argument('aar', type=Path)
    parser.add_argument('--root', type=Path, default=Path(__file__).resolve().parents[2])
    args = parser.parse_args()
    prepare(args.upstream, args.aar, args.root)
