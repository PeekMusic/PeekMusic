#!/usr/bin/env python3
"""Lists files we changed compared to Metrolist that carry no "PeekMusic:" marker.

See docs/fork-differences.md. Needs the `upstream` remote and a recent `git fetch upstream`.
"""

import argparse
import re
import subprocess
import sys

SKIPPED = (":!*/values-*", ":!server", ":!website", ":!windows-installer", ":!fastlane")
# No comments possible, or the whole file is ours.
SKIPPED_SUFFIXES = (".json", ".png", ".webp", ".svg", ".ico", ".icns", ".jar", ".lock", ".txt", ".md")
# A comment that starts with PeekMusic, in Kotlin, Swift, YAML, shell or XML.
MARKER = re.compile(r"(?://|#|/?\*|<!--)\s*PeekMusic\b")
SMALL_CHANGE = 8


def git(*arguments):
    return subprocess.run(["git", *arguments], check=True, capture_output=True, text=True).stdout


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", default="upstream/main", help="what to compare with (default: upstream/main)")
    parser.add_argument("--all", action="store_true", help="also list files with only a few changed lines")
    arguments = parser.parse_args()

    changes = git("diff", "--no-renames", "--diff-filter=M", "--numstat", f"{arguments.base}...HEAD", "--", ".", *SKIPPED)
    missing = []
    for line in changes.splitlines():
        added, removed, path = line.split("\t")
        if added == "-" or path.endswith(SKIPPED_SUFFIXES):
            continue
        if int(added) + int(removed) <= SMALL_CHANGE and not arguments.all:
            continue
        if not MARKER.search(git("show", f"HEAD:{path}")):
            missing.append((int(added), int(removed), path))

    for added, removed, path in sorted(missing, reverse=True):
        print(f"+{added} -{removed}\t{path}")
    print(f"{len(missing)} files without a marker", file=sys.stderr)
    return 1 if missing else 0


if __name__ == "__main__":
    sys.exit(main())
