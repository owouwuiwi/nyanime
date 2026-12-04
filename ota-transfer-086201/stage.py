import hashlib
import json
import os
import shutil
import subprocess
import tarfile
import tempfile
from pathlib import Path

REPO = "owouwuiwi/nyanime"
TAG = "v0.86.2.1"
RELEASE_ID = int((Path(__file__).parent / "release-id.txt").read_text())
SOURCE_NAME = "Nyanime-Source-0.86.2.1.zip"
BASE_NAME = "Nyanime-Source-0.86.2.0.zip"
BASE_URL = f"https://github.com/{REPO}/releases/download/v0.86.2.0/{BASE_NAME}"
HERE = Path(__file__).parent
EXPECTED = json.loads((HERE / "expected-uploads.json").read_text())
DIRECT_FILENAMES = ["Nyanime-Native-Manifest-0.86.2.1.json", "Nyanime-Release-v3.json", "SHA256SUMS"]
SOURCE_DELTA = "source-transport.vcdiff"

def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()

def gh(*args):
    return subprocess.check_output(["gh", *args], text=True)

def list_assets():
    items = json.loads(gh("api", f"repos/{REPO}/releases/{RELEASE_ID}/assets?per_page=100"))
    return {item["name"]: item for item in items}

def matches(asset, expected):
    return asset and asset["state"] == "uploaded" and asset.get("digest") == "sha256:" + expected

def unpack(directory):
    needed = {name for name in EXPECTED if name.endswith(".vcdiff")} | {SOURCE_DELTA}
    with tarfile.open(HERE / "asset-transport.tar.xz", "r:xz") as archive:
        members = archive.getmembers()
        assert {item.name for item in members} == needed and len(members) == len(needed)
        for item in members:
            assert item.isfile() and item.size < 100 << 20
            with archive.extractfile(item) as source, (directory / item.name).open("wb") as target:
                shutil.copyfileobj(source, target)

def main():
    assert os.environ["GITHUB_REPOSITORY"] == REPO
    release = json.loads(gh("api", f"repos/{REPO}/releases/{RELEASE_ID}"))
    assert release["tag_name"] == TAG and release["draft"] and release["author"]["login"] == "github-actions[bot]"
    assert EXPECTED and all(not name.lower().endswith(".apk") for name in EXPECTED)
    assert set(DIRECT_FILENAMES) | {SOURCE_NAME} == {name for name in EXPECTED if not name.endswith(".vcdiff")}
    with tempfile.TemporaryDirectory(prefix="verified-ota-") as scratch:
        directory = Path(scratch)
        unpack(directory)
        previous = directory / BASE_NAME
        subprocess.run(["curl", "--fail", "--silent", "--show-error", "--location", "--retry", "4", "--output",
                        str(previous), BASE_URL], check=True)
        assert digest(previous) == (HERE / "base-digest.txt").read_text().strip()
        subprocess.run(["xdelta3", "-d", "-s", str(previous), str(directory / SOURCE_DELTA),
                        str(directory / SOURCE_NAME)], check=True)
        for name in DIRECT_FILENAMES:
            shutil.copyfile(HERE / name, directory / name)
        for name, expected in EXPECTED.items():
            assert digest(directory / name) == expected, name

        assets = list_assets()
        for name, expected in EXPECTED.items():
            if matches(assets.get(name), expected):
                continue
            assert name not in assets, name
            result = subprocess.run(["gh", "release", "upload", TAG, str(directory / name), "-R", REPO])
            if result.returncode:
                assert matches(list_assets().get(name), expected), name
            print(f"Staged {name}", flush=True)

        staged = list_assets()
        assert set(staged) == set(EXPECTED)
        assert all(matches(staged.get(name), expected) for name, expected in EXPECTED.items())
        print(f"All {len(EXPECTED)} staged assets match the reviewed manifest.", flush=True)

if __name__ == "__main__":
    main()
