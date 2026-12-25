#!/usr/bin/env python3
"""Point the download links on peekmusic.org to a published release.

The website loads nothing from other hosts, so it cannot ask GitHub for the newest version itself.
Run this after publishing a release, then deploy website/index.html. Exits with 1 if a file is
missing on GitHub, for example because the release is still a draft.
"""

import argparse
import re
import sys
import urllib.error
import urllib.request
from pathlib import Path

PAGE = Path(__file__).resolve().parent.parent / "website" / "index.html"
LINK = re.compile(r"(https://github\.com/PeekMusic/PeekMusic/releases/download/)v(\d+\.\d+\.\d+)/([^\"\s<]+)")
LABEL = re.compile(r"(<span data-version>)[^<]*(</span>)")


def update(html: str, version: str) -> str:
    html = LINK.sub(lambda m: f"{m[1]}v{version}/{m[3].replace(m[2], version)}", html)
    return LABEL.sub(rf"\g<1>{version}\g<2>", html)


def reachable(url: str) -> bool:
    try:
        with urllib.request.urlopen(urllib.request.Request(url, method="HEAD"), timeout=30):
            return True
    except (urllib.error.URLError, TimeoutError):
        return False


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("version", help="version without the leading v, such as 2.6.0")
    version = parser.parse_args().version
    if not re.fullmatch(r"\d+\.\d+\.\d+", version):
        parser.error("version must look like 2.6.0")
    html = update(PAGE.read_text(encoding="utf-8"), version)
    PAGE.write_text(html, encoding="utf-8")
    urls = sorted({m[0] for m in LINK.finditer(html)})
    missing = [url for url in urls if not reachable(url)]
    for url in missing:
        print(f"missing: {url}", file=sys.stderr)
    print(f"{len(urls) - len(missing)} of {len(urls)} downloads found for {version}")
    sys.exit(1 if missing or not urls else 0)
