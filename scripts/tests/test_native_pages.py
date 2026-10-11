import io
from pathlib import Path
import struct
import tempfile
import unittest
import zipfile

from scripts.verify_native_pages import PROGRAM_HEADER, apk_inputs, verify, verify_elf


def library(align=16384, address=0, machine=183):
    header = bytearray(64)
    header[:6] = b'\x7fELF\x02\x01'
    struct.pack_into('<H', header, 18, machine)
    struct.pack_into('<Q', header, 32, 64)
    struct.pack_into('<HH', header, 54, PROGRAM_HEADER.size, 1)
    return bytes(header) + PROGRAM_HEADER.pack(1, 5, 0, address, 0, 64, 64, align)


class NativePageTest(unittest.TestCase):
    def test_accepts_literal_paths_and_quoted_patterns_and_fails_on_any_missing_input(self):
        with tempfile.TemporaryDirectory() as root:
            folder = Path(root)
            targets = [folder / 'arm64-v8a.apk', folder / 'x86_64.apk']
            for path in targets:
                path.touch()
            self.assertEqual(list(apk_inputs(targets)), targets)
            self.assertEqual(list(apk_inputs([folder / '*.apk'])), targets)
            with self.assertRaises(SystemExit):
                list(apk_inputs([*targets, folder / 'missing*.apk']))

    def test_checks_all_64_bit_libraries_only(self):
        data = io.BytesIO()
        with zipfile.ZipFile(data, 'w') as archive:
            archive.writestr('lib/arm64-v8a/libone.so', library())
            archive.writestr('lib/x86_64/libtwo.so', library(machine=62))
            archive.writestr('lib/x86/libthree.so', b'32-bit')
        self.assertEqual(verify(data), 2)

    def test_fails_on_stale_architecture_or_bad_alignment(self):
        for blob in [library(4096), library(address=4096), library(machine=62), library()[:-1]]:
            with self.subTest(header=blob), self.assertRaises(ValueError):
                verify_elf(blob, 'arm64-v8a')
