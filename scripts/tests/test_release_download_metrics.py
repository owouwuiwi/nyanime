from io import BytesIO
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from urllib.error import URLError

from scripts import release_download_metrics as metrics


def response(value, more=False):
    result = BytesIO(json.dumps(value).encode())
    result.headers = {"Link": '<https://api.github.com/example?page=2>; rel="next"'} if more else {}
    return result


def asset(asset_id, name, count, created_at="2026-11-25T00:00:00Z", state="uploaded"):
    return dict(id=asset_id, name=name, download_count=count, created_at=created_at, state=state)


def release(assets, tag="v0.84.1.1", published_at="2026-11-26T00:00:00Z", draft=False):
    return dict(tag_name=tag, assets=assets, published_at=published_at, draft=draft)


APK = "Nyanime-Production-0.84.1.1-arm64-v8a.apk"
PATCH = "Nyanime-Delta-0123456789abcdef-0.84.1.1-arm64-v8a.vcdiff"
LEGACY = "Nyanime-Delta-fedcba9876543210-0.84.1.1-arm64-v8a.nyadelta"


def counters(date, assets):
    return {"sampled_at": date, "assets": assets}


class ReleaseDownloadMetricsTest(unittest.TestCase):
    def test_pagination_and_official_assets_only(self):
        first = release([
            asset(1, APK, 8),
            asset(2, "Nyanime-Release-v3.json", 30),
            asset(3, "Nyanime-Source-0.84.1.1.zip", 40),
            asset(4, "Nyanime-Production-0.84.1.1-unknown.apk", 13),
            asset(5, APK, 3, state="starter"),
        ])
        published_preview = release([asset(6, PATCH, 9), asset(7, LEGACY, 10)]) | {"prerelease": True}
        with patch.object(metrics, "urlopen", side_effect=[
            response([first, release([asset(8, APK, 1)], draft=True)], more=True),
            response([published_preview, release([asset(9, APK, 1)], tag="r300"),
                      release([asset(10, APK, 1)], tag="v0.84.9.9")]),
        ]) as request:
            sample = metrics.snapshot()
        self.assertEqual({"1": "apk", "6": "patch", "7": "patch"},
                         {key: value["kind"] for key, value in sample["assets"].items()})
        self.assertTrue(request.call_args_list[1].args[0].full_url.endswith("&page=2"))
        self.assertEqual("2026-11-26T00:00:00+00:00", sample["assets"]["1"]["public_from"])

    def test_first_snapshot_does_not_report_historical_downloads(self):
        current = counters("2026-11-29T07:00:00Z", {"1": {"count": 4000}})
        result = metrics.report(None, current)
        self.assertIn("Prima rilevazione", result)
        self.assertNotIn("4000", result)

    def test_actual_interval_new_assets_and_separate_patch_downloads(self):
        existed = {"name": APK, "kind": "apk", "public_from": "2026-11-24T00:00:00Z"}
        added = {"kind": "patch", "public_from": "2026-11-26T12:00:00Z"}
        old = counters("2026-11-26T07:00:00Z", {"1": existed | {"count": 4000}})
        new = counters("2026-11-29T07:02:00Z", {
            "1": existed | {"count": 4002},
            "2": added | {"count": 9, "name": PATCH},
            "3": added | {"count": 4, "name": LEGACY},
        })
        result = metrics.report(old, new)
        self.assertIn("26/11/2026", result)
        self.assertIn("29/11/2026", result)
        self.assertIn("| APK completi | 2 |", result)
        self.assertIn("| Patch OTA | 13 |", result)
        self.assertIn("| **Totale** | **15** |", result)

    def test_reset_removed_asset_and_preexisting_asset_without_baseline(self):
        base = {"name": APK, "kind": "apk", "count": 5, "public_from": "2026-11-25T00:00:00Z"}
        old = counters("2026-11-26T07:00:00Z", {"1": base, "2": base | {"name": PATCH}})
        new = counters("2026-11-27T07:00:00Z", {
            "1": base | {"count": 1},
            "3": base | {"name": LEGACY, "count": 10},
        })
        result = metrics.report(old, new)
        self.assertIn("| **Totale** | **0** |", result)
        for message in ("Contatore diminuito", "Asset rimosso", "Contatore precedente assente"):
            self.assertIn(message, result)

    def test_api_failure_leaves_previous_snapshot_and_creates_no_new_one(self):
        with TemporaryDirectory() as directory:
            prior = Path(directory) / "previous.json"
            target = Path(directory) / "snapshot.json"
            baseline = '{"sampled_at":"2026-11-26T00:00:00Z","assets":{}}\n'
            prior.write_text(baseline)
            with patch.object(metrics, "urlopen", side_effect=[
                response([release([asset(1, APK, 5)])], more=True), URLError("connection failure"),
            ]), patch("sys.argv", ["metrics", "--previous", str(prior), "--snapshot", str(target)]):
                with self.assertRaises(URLError):
                    metrics.main()
            self.assertFalse(target.exists())
            self.assertEqual(baseline, prior.read_text())

    def test_duplicate_ids_fail_even_across_pages(self):
        repeated = release([asset(1, APK, 8)])
        with patch.object(metrics, "urlopen", side_effect=[response([repeated], more=True), response([repeated])]):
            with self.assertRaisesRegex(ValueError, "duplicate"):
                metrics.snapshot()
