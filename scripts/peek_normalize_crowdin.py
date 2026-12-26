#!/usr/bin/env python3
# PeekMusic, a fork of Metrolist (C) 2026
# Licensed under GPL-3.0 | See git history for contributors
"""Undo Crowdin's Android escaping in peek_strings.xml and add the plural form it leaves out.

Crowdin exports these Compose Multiplatform catalogs as Android XML (see .github/workflows/peek-crowdin.yml) and writes \\' \\" \\@ \\? into translations.
Compose shows those backslashes literally, so they are removed here; \\n, \\t and \\u stay.
Its Android export also omits the CLDR `many` form of languages such as French. As in crowdin-post-export.js, `other` is copied there.
Run with no arguments to fix every locale's peek_strings.xml in place.
"""

import re
import sys
from pathlib import Path

from check_translation_mechanics import CATEGORIES, locale_for_directory

RESOURCES = Path(__file__).resolve().parents[1] / "shared/src/commonMain/composeResources"
ANDROID_ESCAPE = re.compile(r"\\(['\"@?])")
PLURALS = re.compile(r"<plurals\b.*?</plurals>", re.DOTALL)
OTHER_ITEM = re.compile(r'[ \t]*<item quantity="other">.*?</item>\n?', re.DOTALL)


def add_many(plurals: re.Match) -> str:
    text = plurals.group()
    if 'quantity="many"' in text:
        return text
    return OTHER_ITEM.sub(lambda other: other.group().replace('"other"', '"many"', 1) + other.group(), text)


def normalize(text: str, directory: str) -> str:
    text = ANDROID_ESCAPE.sub(r"\1", text)
    # Where `many` differs from `other`, as in Polish, a missing form stays an error.
    omits_many = CATEGORIES.get(locale_for_directory(directory)) == {"one", "many", "other"}
    return PLURALS.sub(add_many, text) if omits_many else text


def main() -> int:
    changed = 0
    for path in sorted(RESOURCES.glob("values-*/peek_strings.xml")):
        original = path.read_text(encoding="utf-8")
        fixed = normalize(original, path.parent.name)
        if fixed != original:
            path.write_text(fixed, encoding="utf-8")
            changed += 1
            print(f"normalized {path.relative_to(RESOURCES)}")
    print(f"{changed} file(s) changed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
