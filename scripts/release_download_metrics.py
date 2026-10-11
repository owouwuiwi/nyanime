"""Measure changes in the public GitHub counters for Nyanime application assets."""

import argparse
from datetime import datetime, timezone
import json
from pathlib import Path
import re
from urllib.request import Request, urlopen
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

from scripts.release_graph import ABIS, apk_name, patch_name

RELEASES_URL = "https://api.github.com/repos/owouwuiwi/nyanime/releases"
NUMERIC_TAG = re.compile(r"v([0-9]+(?:\.[0-9]+){2,3})")
ABI_SUFFIX = "|".join(sorted(ABIS))


def releases():
    page = 1
    while True:
        request = Request(
            f"{RELEASES_URL}?per_page=100&page={page}",
            headers={"Accept": "application/vnd.github+json", "User-Agent": "Nyanime-release-download-metrics"},
        )
        with urlopen(request, timeout=20) as response:
            batch = json.load(response)
            has_next = 'rel="next"' in response.headers.get("Link", "")
        if not isinstance(batch, list):
            raise ValueError("Unexpected GitHub release list")
        yield from batch
        if not has_next:
            return
        page += 1


def asset_kind(name, version):
    prefix = re.fullmatch(rf"Nyanime-Delta-([0-9a-f]{{16}})-[0-9.]+-({ABI_SUFFIX})\.(vcdiff|nyadelta)", name)
    if prefix:
        sha, abi, extension = prefix.groups()
        if name == patch_name({"sha256": sha}, {"versionName": version, "abi": abi}, 3 if extension == "vcdiff" else 2):
            return "patch"
    if any(name == apk_name({"versionName": version, "abi": abi}) for abi in ABIS):
        return "apk"
    return None


def snapshot():
    assets = {}
    for release in releases():
        tag = NUMERIC_TAG.fullmatch(release["tag_name"])
        if tag is None or release["draft"]:
            continue
        published = datetime.fromisoformat(release["published_at"])
        for asset in release["assets"]:
            kind = asset_kind(asset["name"], tag[1])
            if kind is None or asset["state"] != "uploaded":
                continue
            asset_id = str(asset["id"])
            count = asset["download_count"]
            if asset_id in assets or type(count) is not int or count < 0:
                raise ValueError(f"Invalid or duplicate GitHub counter for asset {asset_id}")
            public_from = max(published, datetime.fromisoformat(asset["created_at"]))
            assets[asset_id] = {
                "name": asset["name"],
                "kind": kind,
                "count": count,
                "public_from": public_from.isoformat(),
            }
    if not assets:
        raise ValueError("GitHub returned no Nyanime application assets")
    return {"sampled_at": datetime.now(timezone.utc).isoformat(timespec="seconds"), "assets": assets}


def display_time(timestamp):
    time = datetime.fromisoformat(timestamp)
    try:
        time = time.astimezone(ZoneInfo("Europe/Rome"))
    except ZoneInfoNotFoundError:
        time = time.astimezone(timezone.utc)
    return time.strftime("%d/%m/%Y %H:%M:%S %Z")


def report(previous, current):
    end = display_time(current["sampled_at"])
    assets = current["assets"]
    if previous is None:
        return f"## Download Nyanime\n\nPrima rilevazione alle {end}. Contatori di partenza registrati per {len(assets)} asset.\n"

    start = datetime.fromisoformat(previous["sampled_at"])
    if start >= datetime.fromisoformat(current["sampled_at"]):
        raise ValueError("The previous snapshot must be older than the current one")

    old_assets = previous["assets"]
    totals = {"apk": 0, "patch": 0}
    anomalies = []
    for asset_id, asset in assets.items():
        old = old_assets.get(asset_id)
        if old is None and datetime.fromisoformat(asset["public_from"]) <= start:
            anomalies.append(f"Contatore precedente assente per `{asset['name']}`.")
            continue
        change = asset["count"] - (old["count"] if old is not None else 0)
        if change < 0:
            anomalies.append(f"Contatore diminuito per `{asset['name']}` ({old['count']} → {asset['count']}).")
            continue
        totals[asset["kind"]] += change

    for asset_id in old_assets.keys() - assets.keys():
        anomalies.append(f"Asset rimosso o non disponibile: `{old_assets[asset_id]['name']}`.")

    lines = [
        "## Download Nyanime",
        "",
        f"Intervallo da {display_time(previous['sampled_at'])} a {end}.",
        "",
        "| Tipo | Download |",
        "| --- | ---: |",
        f"| APK completi | {totals['apk']} |",
        f"| Patch OTA | {totals['patch']} |",
        f"| **Totale** | **{sum(totals.values())}** |",
        "",
        "I valori contano i download degli asset. Ogni patch di un aggiornamento concatenato conta a sé.",
    ]
    if anomalies:
        lines.extend(["", "### Contatori da verificare", "", *[f"- {item}" for item in sorted(anomalies)]])
    return "\n".join(lines) + "\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--previous", required=True, type=Path)
    parser.add_argument("--snapshot", required=True, type=Path)
    args = parser.parse_args()
    previous = json.loads(args.previous.read_text(encoding="utf-8")) if args.previous.exists() else None
    current = snapshot()
    summary = report(previous, current)
    args.snapshot.write_text(json.dumps(current, sort_keys=True) + "\n", encoding="utf-8")
    print(summary, end="")


if __name__ == "__main__":
    main()
