from itertools import count
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET

from scripts import test_preview_upgrade as upgrade


NOTE = "Conserva il PNG originale per recuperare la libreria e le impostazioni."
PNG = bytes.fromhex(
    "89504e470d0a1a0a0000000d4948445200000001000000010804000000b51c0c02"
    "0000000b4944415478da6364f80f00010501012718e3660000000049454e44ae426082"
)
NAME = "Nyanime_2026-12-12_11-00-15-123.png"
GUIDE = ["How it works", "Continue", "Create and verify PNG", "Confirm and save",
         ("Backup verified", "Start Nyanime")]
OLD = ["Continue"] * 4 + ["Start Nyanime", "Use Flat", "Library"]


class PrivatePatchTest(unittest.TestCase):
    def setUp(self):
        self.metadata = dict(versionName="1.0.0.0", delivery="patches", channel="recommended",
                             sourceRevision="a" * 40, applicationId=upgrade.APPLICATION_ID,
                             certificateSha256=upgrade.CERTIFICATE)
        self.enterContext(patch.dict(os.environ, DEV_RECOMMENDED_PATCH="true", MAIN_STAGE_CHANNEL="", PUBLISHED_CHANNEL="",
                                     GITHUB_REF="refs/heads/dev", GITHUB_SHA="a" * 40))
        self.main = dict(DEV_RECOMMENDED_PATCH="false", MAIN_STAGE_CHANNEL="recommended",
                         GITHUB_ACTIONS="true", GITHUB_REPOSITORY=upgrade.SOURCE_REPOSITORY,
                         GITHUB_REF="refs/heads/main", GITHUB_EVENT_NAME="push")

    def test_main_accepts_both_signed_patch_channels_on_the_same_build(self):
        for channel in ("preview", "recommended"):
            for event in ("push", "workflow_dispatch"):
                with patch.dict(os.environ, self.main | dict(MAIN_STAGE_CHANNEL=channel, GITHUB_EVENT_NAME=event)):
                    self.assertEqual(upgrade.checked_version(self.metadata | dict(channel=channel)), "1.0.0.0")

    def test_signed_full_update_requires_a_checkpoint_plan(self):
        candidate = self.metadata | dict(versionName="1.0.1.0", delivery="full")
        with patch.dict(os.environ, self.main):
            self.assertEqual(upgrade.checked_version(candidate), "1.0.1.0")
            with self.assertRaisesRegex(ValueError, "identity or channel"):
                upgrade.checked_version(candidate | dict(versionName="0.79.0.0"))

    def test_return_checkpoint_uses_the_older_signed_base_for_its_emulator_check(self):
        self.assertEqual(upgrade.base_version("0.87.1.0"), "0.84.1.8")
        candidate = self.metadata | dict(versionName="0.87.1.0", delivery="full")
        with patch.dict(os.environ, self.main):
            self.assertEqual(upgrade.checked_version(candidate), "0.87.1.0")

    def test_main_rejects_unrelated_builds_and_channel_overrides(self):
        for change in (dict(GITHUB_REF="refs/heads/dev"), dict(GITHUB_SHA="b" * 40),
                       dict(GITHUB_EVENT_NAME="pull_request"), dict(GITHUB_REPOSITORY="other/repo"),
                       dict(GITHUB_ACTIONS="false"), dict(MAIN_STAGE_CHANNEL="preview"),
                       dict(PUBLISHED_CHANNEL="recommended"), dict(DEV_RECOMMENDED_PATCH="true")):
            with self.subTest(change=change), patch.dict(os.environ, self.main | change):
                with self.assertRaises(ValueError):
                    upgrade.checked_version(self.metadata)

    def test_only_same_dev_revision_can_supply_recommended_patch(self):
        for field, value in (("GITHUB_SHA", "b" * 40), ("GITHUB_REF", "refs/heads/main")):
            with patch.dict(os.environ, {field: value}), self.assertRaisesRegex(ValueError, "dev revision"):
                upgrade.prepare(self.metadata)
        with patch.dict(os.environ, DEV_RECOMMENDED_PATCH="false", PUBLISHED_CHANNEL="preview"):
            with self.assertRaisesRegex(ValueError, "identity or channel"):
                upgrade.prepare(self.metadata)
        for field, value in (("channel", "preview"), ("delivery", "full"), ("certificateSha256", "bad")):
            with self.assertRaisesRegex(ValueError, "identity or channel"):
                upgrade.prepare(self.metadata | {field: value})

    def test_missing_private_patch_cannot_fall_back_to_public_download(self):
        base = dict(versionName="0.87.0.0", abi="x86_64", sha256="b" * 64)
        target = dict(versionName="1.0.0.0", abi="x86_64", sha256="c" * 64)
        graph = dict(schema=3, packages=[base, target], targets=[target["sha256"]],
                     patches=[{"from": base["sha256"], "to": target["sha256"]}])
        self.enterContext(patch.object(upgrade, "PREVIEW", Path(self.enterContext(tempfile.TemporaryDirectory()))))
        self.enterContext(patch.object(upgrade, "base_version", return_value=base["versionName"]))
        self.enterContext(patch.object(upgrade.release_graph, "publication_graph", return_value=graph))
        self.enterContext(patch.object(upgrade.release_graph, "reconstruct"))
        for context in ({}, self.main):
            with patch.dict(os.environ, context), patch.object(upgrade.release_graph, "fetch") as fetch:
                with self.assertRaisesRegex(ValueError, "missing its direct patch"):
                    upgrade.prepare(self.metadata)
                fetch.assert_not_called()


class OfflineUpgradeTest(unittest.TestCase):
    def setUp(self):
        evidence = Path(self.enterContext(tempfile.TemporaryDirectory()))
        self.enterContext(patch.object(upgrade, "EVIDENCE", evidence))
        self.enterContext(patch.dict(os.environ, GITHUB_ACTIONS="true"))
        self.base = self.enterContext(patch.object(upgrade, "base_version", return_value="0.87.0.0"))
        self.enterContext(patch.object(upgrade, "time")).monotonic.side_effect = count().__next__
        self.enterContext(patch.object(upgrade, "adb", side_effect=self.device))
        self.before = OLD.copy()
        self.target = "1.0.0.0"
        self.after = GUIDE + [(self.target, NOTE, "Continue"), "Home"]
        self.installs = []
        self.files = iter(["", NAME, NAME])
        self.images = iter([PNG, PNG])
        self.airplane = "1"
        (evidence / "installed.md").write_text(f"## {self.target}\n\n- {NOTE}\n", encoding="utf-8")

    def device(self, *args, binary=False):
        if args == ("shell", "getprop", "ro.kernel.qemu"):
            return "1"
        if args == ("shell", "settings", "get", "global", "airplane_mode_on"):
            return self.airplane
        if args[0] == "install":
            self.installs.append(args)
            if args == ("install", upgrade.OLD):
                self.windows = self.before
                self.installed = self.base.return_value
            else:
                self.assertEqual(args, ("install", "-r", upgrade.NEW))
                self.assertEqual(len(self.windows), 1)
                self.windows = self.after
                self.installed = self.target
        elif args == ("shell", "dumpsys", "package", upgrade.APPLICATION_ID):
            return f"    versionName={self.installed}\n"
        elif args == ("exec-out", "cat", "/sdcard/window.xml"):
            root = ET.Element("hierarchy")
            labels = self.windows[0]
            if labels == "Scrollable dialog":
                ET.SubElement(root, "node", package=upgrade.APPLICATION_ID, scrollable="true",
                              bounds="[20,100][380,900]")
            for label in labels if isinstance(labels, tuple) else (labels,):
                ET.SubElement(root, "node", text=label, bounds="[20,30][80,90]", enabled="true")
            return ET.tostring(root)
        elif args[:3] == ("shell", "input", "tap"):
            self.assertEqual(args[3:], (50, 60))
            self.windows.pop(0)
        elif args[:3] == ("shell", "input", "swipe"):
            self.assertEqual(args[3:], (200, 700, 200, 300, 350))
            self.assertEqual(self.windows.pop(0), "Scrollable dialog")
        elif args[0] == "shell" and "ls -1 /sdcard/Download/Nyanime" in args[1]:
            return next(self.files)
        elif args == ("exec-out", "cat", f"/sdcard/Download/Nyanime/{NAME}"):
            self.assertTrue(binary)
            return next(self.images)
        return b"screenshot" if binary else ""

    def test_existing_install_must_confirm_backup_before_reviewed_notes(self):
        upgrade.exercise(self.target)
        self.assertEqual(self.installs, [("install", upgrade.OLD), ("install", "-r", upgrade.NEW)])
        self.assertEqual(self.windows, ["Home"])
        expected = ["before", "upgrade-first-backup", "offline-upgrade", "after"]
        expected += [f"opening-{index:02d}" for index in range(1, 13)]
        self.assertEqual({file.stem for file in upgrade.EVIDENCE.glob("*.png")}, set(expected))

    def test_italian_setup_completes_gate_on_previous_release_only(self):
        self.base.return_value = "1.0.0.0"
        self.before = ["Continua"] * 4 + [
            "Completa la guida", "Come funziona", "Continua", "Crea e verifica il PNG",
            "Confermo e salvo", ("Backup verificato", "Entra in Nyanime"), "Usa Flat", "Libreria",
        ]
        self.after = [("1.0.1.0", NOTE, "Continua"), "Libreria"]
        self.target = "1.0.1.0"
        upgrade.exercise(self.target)
        self.assertEqual(self.windows, ["Libreria"])
        self.assertTrue((upgrade.EVIDENCE / "before-first-backup.png").exists())
        self.assertFalse((upgrade.EVIDENCE / "upgrade-first-backup.png").exists())

    def test_historical_upgrade_keeps_original_welcome_and_notes(self):
        self.base.return_value = "0.86.2.2"
        self.target = "0.87.0.0"
        self.after = [(self.target, NOTE, "Continue"), "Library"]
        self.files = iter([])
        upgrade.exercise(self.target)
        self.assertEqual(self.windows, ["Library"])

    def test_older_checkpoint_can_reach_home_before_the_style_choice_was_introduced(self):
        self.base.return_value = "0.84.1.8"
        self.target = "0.87.1.0"
        self.before = ["Continue"] * 4 + ["Start Nyanime", "Home"]
        self.after = [(self.target, NOTE, "Continue"), "Use Flat", "Home"]
        upgrade.exercise(self.target)
        self.assertEqual(self.windows, ["Home"])
        self.assertEqual(self.installs, [("install", upgrade.OLD), ("install", "-r", upgrade.NEW)])

    def test_missing_first_gate_is_not_treated_as_success(self):
        self.after = [(self.target, NOTE, "Continue"), "Home"]
        with self.assertRaisesRegex(TimeoutError, "How it works"):
            upgrade.exercise(self.target)

    def test_completed_gate_must_not_reappear_on_upgrade(self):
        self.base.return_value = "1.0.0.0"
        self.before = ["Continue"] * 4 + ["Finish setup"] + GUIDE + ["Use Flat", "Home"]
        self.target = "1.0.1.0"
        self.after = GUIDE + [(self.target, NOTE, "Continue"), "Library"]
        with self.assertRaisesRegex(TimeoutError, "1.0.1.0"):
            upgrade.exercise(self.target)

    def test_unverified_backup_screen_is_not_sufficient(self):
        self.after[4] = "Start Nyanime"
        with self.assertRaisesRegex(TimeoutError, "Backup verified"):
            upgrade.exercise(self.target)

    def test_success_without_explicit_confirmation_fails(self):
        self.after.remove("Confirm and save")
        with self.assertRaisesRegex(TimeoutError, "Confirm and save"):
            upgrade.exercise(self.target)
        self.assertFalse((upgrade.EVIDENCE / "offline-upgrade.png").exists())

    def test_small_screen_scrolls_to_confirmation(self):
        self.after.insert(3, "Scrollable dialog")
        upgrade.exercise(self.target)
        self.assertEqual(self.windows, ["Home"])

    def test_incomplete_previous_welcome_does_not_install_update(self):
        self.before.remove("Start Nyanime")
        with self.assertRaisesRegex(TimeoutError, "Start Nyanime"):
            upgrade.exercise(self.target)
        self.assertEqual(self.installs, [("install", upgrade.OLD)])

    def test_stale_notes_still_fail_after_creating_png(self):
        self.after[-2] = (self.target, "Old changelog", "Continue")
        with self.assertRaisesRegex(ValueError, "reviewed history"):
            upgrade.exercise(self.target)

    def test_preexisting_png_does_not_prove_creation(self):
        self.files = iter([NAME, NAME])
        with self.assertRaisesRegex(ValueError, "exactly one new"):
            upgrade.exercise(self.target)

    def test_truncated_png_fails_even_with_a_success_screen(self):
        self.images = iter([PNG[:-1]])
        with self.assertRaisesRegex(ValueError, "Incomplete"):
            upgrade.exercise(self.target)

    def test_upgrade_must_preserve_previous_backup(self):
        self.base.return_value = "1.0.0.0"
        self.before = ["Continue"] * 4 + ["Finish setup"] + GUIDE + ["Use Flat", "Home"]
        self.target = "1.0.1.0"
        self.after = [(self.target, NOTE, "Continue"), "Library"]
        self.files = iter(["", NAME, ""])
        with self.assertRaisesRegex(ValueError, "changed"):
            upgrade.exercise(self.target)

    def test_offline_guard_prevents_installation(self):
        self.airplane = "0"
        with self.assertRaisesRegex(RuntimeError, "Offline mode"):
            upgrade.exercise(self.target)
        self.assertEqual(self.installs, [])
