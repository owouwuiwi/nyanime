#!/usr/bin/env python3
"""Pin published Android version codes for the offline post-update summary."""

import argparse
import json
import re
from pathlib import Path
from urllib.request import Request, urlopen

from release_notes import categorized_sections
from release_version import VERSION_PATTERN

RELEASES = 'https://api.github.com/repos/owouwuiwi/nyanime/releases'
OUTPUT = Path('app/src/main/assets/nyanime-release-history.tsv')


def public_releases():
    page = 1
    while True:
        request = Request(f'{RELEASES}?per_page=100&page={page}', headers={
            'Accept': 'application/vnd.github+json',
            'User-Agent': 'Nyanime release history',
        })
        with urlopen(request, timeout=25) as response:
            batch = json.load(response)
        if not isinstance(batch, list):
            raise ValueError('Unexpected public releases response')
        yield from batch
        if len(batch) < 100:
            return
        page += 1


def history(manifests, changelog, releases):
    documented = set()
    for heading, groups in categorized_sections(changelog):
        version = re.search(r'(?<![\d.])\d+\.\d+\.\d+\.\d+(?![\d.])', heading)
        if version and groups:
            documented.add(version.group())
    rows = {}
    for release in releases:
        tag = release['tag_name']
        version = tag.removeprefix('v')
        if release['draft'] or not release['published_at'] or not VERSION_PATTERN.fullmatch(version):
            continue
        manifest = json.loads((manifests / f'{version}.json').read_text(encoding='utf-8'))
        code = manifest['versionCode']
        channel = 'preview' if release['prerelease'] else 'recommended'
        if (manifest['versionName'] != version or manifest['channel'] != channel or type(code) is not int or
                code <= 0 or code in rows or version not in documented):
            raise ValueError(f'Public release metadata or changelog does not match {tag}')
        rows[code] = (version, channel)
    if not rows:
        raise ValueError('No published versions found')
    return ''.join(f'{code}\t{version}\t{channel}\n' for code, (version, channel) in sorted(rows.items()))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--public-checkout', type=Path, required=True)
    parser.add_argument('--check', action='store_true')
    args = parser.parse_args()
    text = history(args.public_checkout / 'releases', Path('CHANGELOG.md').read_text(encoding='utf-8'), public_releases())
    if args.check:
        if OUTPUT.read_text(encoding='utf-8') != text:
            raise SystemExit('The offline release history needs refreshing before signing')
    else:
        OUTPUT.parent.mkdir(parents=True, exist_ok=True)
        OUTPUT.write_text(text, encoding='utf-8', newline='\n')
    print(f'{len(text.splitlines())} published versions with offline notes')


if __name__ == '__main__':
    main()
