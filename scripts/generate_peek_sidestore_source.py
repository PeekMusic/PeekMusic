#!/usr/bin/env python3
"""Write PeekMusic's SideStore/AltStore source for a stable release IPA.

Upload it to the release as `peekmusic-altstore.json`, so the source URL stays
https://github.com/PeekMusic/PeekMusic/releases/latest/download/peekmusic-altstore.json.
Upstream's generate_altstore_source.py stays unchanged for Metrolist's own release workflow.
"""

import argparse
import datetime
import json
from pathlib import Path

BUNDLE_ID = "com.peekmusic.app"
MIN_OS_VERSION = "15.0"
ICON_PATH = "desktopApp/src/desktopMain/resources/peek_app_icon.png"


def source(repository: str, version: str, ipa: Path, date: str) -> dict:
    raw = f"https://raw.githubusercontent.com/{repository}/v{version}"
    return {
        "name": "PeekMusic",
        "identifier": "com.peekmusic.source",
        "website": f"https://github.com/{repository}",
        "apps": [
            {
                "name": "PeekMusic",
                "bundleIdentifier": BUNDLE_ID,
                "developerName": "PeekMusic",
                "subtitle": "YouTube Music with your lyrics in sight.",
                "localizedDescription": "A YouTube Music client based on Metrolist, with the lyrics Peek, Canvas and PeekParty.",
                "iconURL": f"{raw}/{ICON_PATH}",
                "versions": [
                    {
                        "version": version,
                        "date": date,
                        "downloadURL": f"https://github.com/{repository}/releases/download/v{version}/{ipa.name}",
                        "size": ipa.stat().st_size,
                        "minOSVersion": MIN_OS_VERSION,
                    }
                ],
            }
        ],
    }


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("repository")
    parser.add_argument("version")
    parser.add_argument("ipa", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    date = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%d")
    args.output.write_text(json.dumps(source(args.repository, args.version, args.ipa, date), indent=2) + "\n")
