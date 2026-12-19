"""Verify a signed OTA and check the first offline launch on a disposable Actions emulator."""
import argparse
import hashlib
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
from scripts.request_publication import SOURCE_REPOSITORY
from scripts.restore_delta_bases import _download_graph
from scripts.vcdiff import apply_patch

PREVIEW = Path("preview")
EVIDENCE = Path("upgrade-evidence")
OLD = PREVIEW / "before.apk"
NEW = PREVIEW / "after.apk"
LEGACY_BACKUP_GUIDE_VERSION = "1.0.0.0"
DOWNLOADS = "/sdcard/Download/Nyanime"


def check_identity(metadata, expected_channel, expected_delivery="patches"):
    version = metadata["versionName"]
    release_graph.version_parts(version)
    if (metadata["applicationId"] != APPLICATION_ID or metadata["certificateSha256"] != CERTIFICATE or
            metadata["delivery"] != expected_delivery or expected_channel not in {"preview", "recommended"} or
            metadata["channel"] != expected_channel):
        raise ValueError("Unexpected OTA identity or channel")
    return version


def checkpoint_plan(version):
    release_graph.version_parts(version)
    return Path(f"distribution/checkpoints/v{version}.json")


def base_version(version):
    release_graph.version_parts(version)
    checkpoint = checkpoint_plan(version)
    path = checkpoint if checkpoint.is_file() else Path(f"distribution/deltas/v{version}.json")
    plan = json.loads(path.read_text(encoding="utf-8"))
    return plan.get("testVersion", plan["version"])


def checked_version(metadata):
    dev_patch = os.environ.get("DEV_RECOMMENDED_PATCH") == "true"
    staged = os.environ.get("MAIN_STAGE_CHANNEL")
    published = os.environ.get("PUBLISHED_CHANNEL")
    if sum(map(bool, (dev_patch, staged, published))) > 1:
        raise ValueError("Conflicting upgrade inputs")
    if staged and (os.environ.get("GITHUB_ACTIONS") != "true" or
                   os.environ.get("GITHUB_REPOSITORY") != SOURCE_REPOSITORY or
                   os.environ.get("GITHUB_EVENT_NAME") not in {"push", "workflow_dispatch"} or
                   os.environ.get("GITHUB_REF") != "refs/heads/main" or
                   metadata["sourceRevision"] != os.environ.get("GITHUB_SHA")):
        raise ValueError("Staged patch must match the private main build")
    if dev_patch and (os.environ.get("GITHUB_REF") != "refs/heads/dev" or
                      metadata["sourceRevision"] != os.environ.get("GITHUB_SHA")):
        raise ValueError("Private patch must match the dev revision")
    delivery = "full" if not dev_patch and checkpoint_plan(metadata["versionName"]).is_file() else "patches"
    return check_identity(metadata, "recommended" if dev_patch else staged or published or "preview", delivery)


def prepare(metadata):
    version = checked_version(metadata)
    previous = base_version(version)
    directory = PREVIEW / "numeric"
    graph = release_graph.publication_graph(directory, metadata, PUBLIC_REPOSITORY)
    target, = (n for n in graph["packages"] if n["abi"] == "x86_64" and n["sha256"] in graph["targets"])

    def verify(file, node):
        release_graph.verify_android(file, node, APPLICATION_ID, CERTIFICATE)

    if metadata["delivery"] == "full":
        plan = json.loads(checkpoint_plan(version).read_text(encoding="utf-8"))
        prior = _download_graph(previous, plan["sha256"], PREVIEW / "previous-graph.json")
        base, = (n for n in prior["packages"] if n["abi"] == "x86_64" and n["sha256"] in prior["targets"])
        release_graph.reconstruct(prior, base["sha256"], OLD, directory, verify=verify)
        bundled = directory / release_graph.apk_name(target)
        if os.environ.get("PUBLISHED_CHANNEL") and not bundled.exists():
            release_graph.fetch(target["url"], NEW, target["size"])
        else:
            bundled.replace(NEW)
    else:
        base, = (n for n in graph["packages"] if n["abi"] == "x86_64" and n["versionName"] == previous)
        edge, = (e for e in graph["patches"] if e["from"] == base["sha256"] and e["to"] == target["sha256"])
        # Replay the same signed source and direct edge used by the app.
        release_graph.reconstruct(graph, base["sha256"], OLD, directory, verify=verify)
        patch = directory / release_graph.patch_name(base, target, graph["schema"])
        if not patch.exists():
            if not os.environ.get("PUBLISHED_CHANNEL"):
                raise ValueError("Private build is missing its direct patch")
            release_graph.fetch(edge["url"], patch, edge["size"])
        if patch.stat().st_size != edge["size"] or sha256(patch) != edge["sha256"]:
            raise ValueError("Unexpected patch bytes")
        apply_patch(OLD, patch, NEW, target["size"])
    if sha256(NEW) != target["sha256"]:
        raise ValueError("Update bytes differ from the signed target")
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
    (EVIDENCE / "installed.md").write_text("## " + section, encoding="utf-8")
    print(f"Verified {base['versionName']} → {version}, {metadata['delivery']}, target {target['sha256']}")
    print(section)


def adb(*args, binary=False):
    return subprocess.check_output(["adb", *map(str, args)], text=not binary, timeout=100)


def capture(name):
    (EVIDENCE / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))


def screen():
    adb("shell", "uiautomator", "dump", "/sdcard/window.xml")
    return ET.fromstring(adb("exec-out", "cat", "/sdcard/window.xml", binary=True))


def scroll_down(root):
    for node in root.iter("node"):
        if node.get("scrollable") != "true" or node.get("package") != APPLICATION_ID:
            continue
        left, top, right, bottom = map(int, re.findall(r"-?\d+", node.get("bounds")))
        if right <= left or bottom <= top:
            continue
        x = (left + right) // 2
        inset = (bottom - top) // 4
        adb("shell", "input", "swipe", x, bottom - inset, x, top + inset, 350)
        time.sleep(0.5)
        return True
    return False


def wait_for(*labels, tap=False, timeout=55, scroll=False):
    deadline = time.monotonic() + timeout
    swipes = 0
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
                if x >= right or y >= bottom:
                    continue
                adb("shell", "input", "tap", (x + right) // 2, (y + bottom) // 2)
                time.sleep(1)
            return root
        if scroll and swipes < 5 and scroll_down(root):
            swipes += 1
    raise TimeoutError(f"Screen did not contain {labels}")


def wait_for_home():
    home_labels = ("Home", "Library", "Libreria")
    style_labels = ("Use Flat", "Usa Flat")
    root = wait_for(*home_labels, *style_labels, scroll=True)
    if any(node.get("text") in style_labels for node in root.iter("node")):
        wait_for(*style_labels, tap=True, scroll=True)
        wait_for(*home_labels)


def backup_files():
    names = adb("shell", f"if [ -d {DOWNLOADS} ]; then ls -1 {DOWNLOADS}; fi")
    return {name for name in names.splitlines() if re.fullmatch(r"Nyanime_[0-9_-]+\.png", name)}


def backup_digest(name):
    # Check the public export, but never put the backup itself into CI artifacts.
    image = adb("exec-out", "cat", f"{DOWNLOADS}/{name}", binary=True)
    if (not image.startswith(b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR") or b"IDAT" not in image or
            not image.endswith(b"\x00\x00\x00\x00IEND\xae\x42\x60\x82")):
        raise ValueError("Incomplete first backup PNG in Download/Nyanime")
    return hashlib.sha256(image).digest()


def create_first_backup(stage):
    wait_for("How it works", "Come funziona", tap=True, scroll=True)
    wait_for("Continue", "Continua", tap=True, scroll=True)
    before = backup_files()
    wait_for("Create and verify PNG", "Crea e verifica il PNG", tap=True, scroll=True)
    wait_for("Confirm and save", "Confermo e salvo", tap=True, scroll=True)
    # Cold emulators may need both independent 180s timeouts for writing and reading the PNG.
    wait_for("Backup verified", "Backup verificato", timeout=420)
    created = backup_files() - before
    if len(created) != 1:
        raise ValueError("Expected exactly one new first backup PNG in Download/Nyanime")
    name, = created
    digest = backup_digest(name)
    capture(f"{stage}-first-backup")
    wait_for("Start Nyanime", "Entra in Nyanime", tap=True, scroll=True)
    return name, digest


def launch(version):
    package = adb("shell", "dumpsys", "package", APPLICATION_ID)
    if not re.search(rf"^\s*versionName={re.escape(version)}\s*$", package, re.MULTILINE):
        raise ValueError(f"Expected installed Nyanime version {version}")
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
        previous = base_version(version)
        old_has_gate = previous == LEGACY_BACKUP_GUIDE_VERSION
        adb("install", OLD)
        launch(previous)
        for _ in range(4):
            wait_for("Continue", "Continua", tap=True)
        if old_has_gate:
            wait_for("Finish setup", "Completa la guida", tap=True)
            backup, digest = create_first_backup("before")
        else:
            wait_for("Start Nyanime", "Entra in Nyanime", tap=True)
        wait_for_home()
        capture("before")
        adb("shell", "am", "force-stop", APPLICATION_ID)
        adb("install", "-r", NEW)
        launch(version)
        # Capture several real frames. Startup cost before the launcher hands control to
        # the app varies on the hosted emulator and the first frame can be the OS icon.
        started = time.monotonic()
        for index in range(1, 13):
            time.sleep(max(0, started + index * 0.8 - time.monotonic()))
            capture(f"opening-{index:02d}")
        # This flow is only needed when replaying the published 1.0.0.0 release.
        if not old_has_gate and version == LEGACY_BACKUP_GUIDE_VERSION:
            create_first_backup("upgrade")
        root = wait_for(version)
        capture("offline-upgrade")
        history = (EVIDENCE / "installed.md").read_text(encoding="utf-8")
        first_item = next(line[2:] for line in history.splitlines() if line.startswith("- "))
        if not any(first_item[:32] in (node.get("text") or "") for node in root.iter("node")):
            raise ValueError("Offline release note content did not match the reviewed history")
        wait_for("Continue", "Continua", tap=True)
        wait_for_home()
        if old_has_gate and (backup not in backup_files() or backup_digest(backup) != digest):
            raise ValueError("The first backup PNG changed during the in-place upgrade")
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
