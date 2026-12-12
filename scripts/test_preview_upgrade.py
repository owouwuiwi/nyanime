"""Replay a signed direct OTA and check the first offline launch on a disposable Actions emulator."""
import argparse
import json
import os
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET
import zipfile

from scripts import release_graph
from scripts.delta_updates import sha256
from scripts.public_distribution import APPLICATION_ID, CERTIFICATE, PUBLIC_REPOSITORY
from scripts.vcdiff import apply_patch

PREVIEW = Path("preview")
EVIDENCE = Path("upgrade-evidence")
OLD = PREVIEW / "before.apk"
NEW = PREVIEW / "after.apk"


def prepare(metadata):
    version = metadata["versionName"]
    release_graph.version_parts(version)
    if (metadata["applicationId"] != APPLICATION_ID or metadata["certificateSha256"] != CERTIFICATE or
            metadata["delivery"] != "patches" or metadata["channel"] != "preview"):
        raise ValueError("Unexpected OTA identity or channel")
    plan = json.loads(Path(f"distribution/deltas/v{version}.json").read_text())
    directory = PREVIEW / "numeric"
    graph = release_graph.publication_graph(directory, metadata, PUBLIC_REPOSITORY)
    base, = (n for n in graph["packages"] if n["abi"] == "x86_64" and n["versionName"] == plan["version"])
    target, = (n for n in graph["packages"] if n["abi"] == "x86_64" and n["sha256"] in graph["targets"])
    edge, = (e for e in graph["patches"] if e["from"] == base["sha256"] and e["to"] == target["sha256"])

    def verify(file, node):
        release_graph.verify_android(file, node, APPLICATION_ID, CERTIFICATE)

    # Use the same signed checkpoint as the app, then replay the direct edge from an installed base.
    release_graph.reconstruct(graph, base["sha256"], OLD, directory, verify=verify)
    patch = directory / release_graph.patch_name(base, target, graph["schema"])
    if not patch.exists():
        release_graph.fetch(edge["url"], patch, edge["size"])
    if patch.stat().st_size != edge["size"] or sha256(patch) != edge["sha256"]:
        raise ValueError("Unexpected patch bytes")
    apply_patch(OLD, patch, NEW, target["size"])
    if sha256(NEW) != target["sha256"]:
        raise ValueError("Installed-base reconstruction differs from signed target")
    verify(NEW, target)
    history = Path("CHANGELOG.md").read_text(encoding="utf-8")
    with zipfile.ZipFile(NEW) as apk:
        # Optimized Android resources can have shortened file names.
        raw = history.encode("utf-8")
        if not any(apk.read(item) == raw for item in apk.infolist() if item.file_size == len(raw)):
            raise ValueError("The exact reviewed update history is missing from this signed APK")
    section = history.split("\n## ", 2)[1]
    if version not in section.splitlines()[0]:
        raise ValueError("Bundled update history has a different version")
    EVIDENCE.mkdir(exist_ok=True)
    (EVIDENCE / "installed.md").write_text("## " + section)
    print(f"Verified {base['versionName']} → {version}, {edge['size']} bytes, target {target['sha256']}")
    print(section)


def adb(*args, binary=False):
    return subprocess.check_output(["adb", *map(str, args)], text=not binary, timeout=100)


def capture(name):
    (EVIDENCE / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))


def screen():
    adb("shell", "uiautomator", "dump", "/sdcard/window.xml")
    return ET.fromstring(adb("exec-out", "cat", "/sdcard/window.xml", binary=True))


def wait_for(*labels, tap=False):
    deadline = time.monotonic() + 55
    while time.monotonic() < deadline:
        try:
            root = screen()
        except (ET.ParseError, subprocess.CalledProcessError):
            time.sleep(1)
            continue
        for node in root.iter("node"):
            if node.get("text") not in labels or node.get("enabled") != "true":
                continue
            if tap:
                x, y, right, bottom = map(int, re.findall(r"-?\d+", node.get("bounds")))
                adb("shell", "input", "tap", (x + right) // 2, (y + bottom) // 2)
                time.sleep(1)
            return root
    raise TimeoutError(f"Screen did not contain {labels}")


def launch():
    adb("shell", "monkey", "-p", APPLICATION_ID, "-c", "android.intent.category.LAUNCHER", "1")


def exercise(version):
    if os.environ.get("GITHUB_ACTIONS") != "true" or adb("shell", "getprop", "ro.kernel.qemu").strip() != "1":
        raise RuntimeError("Run only on the isolated CI emulator")
    adb("shell", "wm", "dismiss-keyguard")
    adb("shell", "cmd", "connectivity", "airplane-mode", "enable")
    adb("shell", "svc", "wifi", "disable")
    adb("shell", "svc", "data", "disable")
    if adb("shell", "settings", "get", "global", "airplane_mode_on").strip() != "1":
        raise RuntimeError("Offline mode unavailable")
    try:
        adb("install", OLD)
        launch()
        for _ in range(4):
            wait_for("Continue", "Continua", tap=True)
        wait_for("Start Nyanime", "Entra in Nyanime", tap=True)
        wait_for("Use Flat", "Usa Flat", tap=True)
        wait_for("Home", "Library", "Libreria")
        capture("before")
        adb("shell", "am", "force-stop", APPLICATION_ID)
        adb("install", "-r", NEW)
        launch()
        time.sleep(2.5)
        capture("opening")
        root = wait_for(version)
        capture("offline-upgrade")
        first_item = next(line[2:] for line in (EVIDENCE / "installed.md").read_text().splitlines() if line.startswith("- "))
        if not any(first_item[:32] in (node.get("text") or "") for node in root.iter("node")):
            raise ValueError("Offline release note content did not match the reviewed history")
        wait_for("Continue", "Continua", tap=True)
        wait_for("Home", "Library", "Libreria")
        capture("after")
    except Exception:
        capture("failure")
        (EVIDENCE / "crash.txt").write_text(adb("logcat", "-b", "crash", "-d"))
        raise


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("step", choices=("prepare", "exercise"))
    args = parser.parse_args()
    publication = json.loads((PREVIEW / "publication.json").read_text())
    if args.step == "prepare":
        prepare(publication)
    else:
        exercise(publication["versionName"])
