"""Verify that optimized APKs retain the NanoHTTPD method used by extensions."""

import argparse
import zipfile

from scripts.verify_viewmodel_abi import store_members


SESSION = "Lfi/iki/elonen/NanoHTTPD$IHTTPSession;"
GET_HEADERS = (SESSION, "getHeaders", "()Ljava/util/Map;")


def verify(path):
    with zipfile.ZipFile(path) as apk:
        for name in apk.namelist():
            if name.startswith("classes") and name.endswith(".dex") and "/" not in name:
                _, declared = store_members(apk.read(name), owner=SESSION)
                if GET_HEADERS in declared:
                    print(f"APK_NANOHTTPD_ABI_OK: {path}")
                    return
    raise ValueError(f"{path}: NanoHTTPD.IHTTPSession.getHeaders() is missing from the APK")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", nargs="+")
    for apk_path in parser.parse_args().apk:
        verify(apk_path)
