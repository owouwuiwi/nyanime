"""Check every Android 64-bit ELF in the final APK, including third-party AARs."""
import argparse
import glob
from pathlib import Path, PurePosixPath
import struct
import zipfile

from tools.native.player.elf_page_policy import PAGE, relro_page_layout

MACHINES = {'arm64-v8a': 183, 'x86_64': 62}
PROGRAM_HEADER = struct.Struct('<IIQQQQQQ')


def verify_elf(data, abi):
    if (len(data) < 64 or data[:6] != b'\x7fELF\x02\x01'
            or struct.unpack_from('<H', data, 18)[0] != MACHINES[abi]):
        raise ValueError(f'Expected a little-endian 64-bit ELF for {abi}')
    offset, = struct.unpack_from('<Q', data, 32)
    size, count = struct.unpack_from('<HH', data, 54)
    if size != PROGRAM_HEADER.size or offset < 64 or offset + count * size > len(data):
        raise ValueError('Invalid ELF program header table')
    loads, protected = [], []
    for index in range(count):
        kind, flags, start, address, _, length, memory, align = PROGRAM_HEADER.unpack_from(data, offset + index * size)
        if kind == 1:  # PT_LOAD
            if align < PAGE or align & (align - 1) or (start - address) % PAGE:
                raise ValueError('PT_LOAD does not support 16 KiB pages')
            if length > memory or start + length > len(data):
                raise ValueError('Invalid PT_LOAD size')
            loads.append((address, memory, flags))
        elif kind == 0x6474e552:  # PT_GNU_RELRO
            protected.append((address, memory))
    if not loads:
        raise ValueError('Missing PT_LOAD')
    if not relro_page_layout(loads, protected)['relroPageLayoutCompatible']:
        raise ValueError('Incompatible page-rounded RELRO layout')


def verify(apk):
    checked = 0
    with zipfile.ZipFile(apk) as archive:
        for name in archive.namelist():
            parts = PurePosixPath(name).parts
            if len(parts) != 3 or parts[0] != 'lib' or parts[1] not in MACHINES or not name.endswith('.so'):
                continue
            try:
                verify_elf(archive.read(name), parts[1])
            except ValueError as error:
                raise ValueError(f'{name}: {error}') from error
            checked += 1
    return checked


def apk_inputs(patterns):
    """Accept literal paths and the same quoted patterns on Windows and POSIX."""
    for pattern in patterns:
        path = Path(pattern)
        if path.is_file():
            yield path
            continue
        matches = sorted(Path(name) for name in glob.glob(str(pattern)) if Path(name).is_file())
        if not matches:
            raise SystemExit(f'{pattern}: no APK found')
        yield from matches


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('apks', nargs='+', type=Path)
    args = parser.parse_args()
    total = sum(verify(apk) for apk in apk_inputs(args.apks))
    if not total:
        raise SystemExit('No 64-bit libraries found in APK set')
    print(f'Checked 16 KiB page support for {total} 64-bit native libraries')
