#!/usr/bin/env python3
"""Add the upstream MIT license notice to the built native mod archive."""
from __future__ import annotations

import sys
import tempfile
import zipfile
from pathlib import Path

NOTICE_NAME = "THIRD_PARTY_NOTICES.txt"


def main() -> int:
    if len(sys.argv) != 3:
        print("usage: add_native_notice.py <archive.mcmod> <upstream-license>", file=sys.stderr)
        return 2
    archive_path = Path(sys.argv[1])
    license_path = Path(sys.argv[2])
    if not archive_path.is_file() or not license_path.is_file():
        raise FileNotFoundError("Native mod archive or upstream LICENSE not found")

    notice = (
        "ASTRYX native module attribution\n"
        "--------------------------------\n"
        "This build includes selected modules derived from BedrockTools.\n"
        "Original project: https://github.com/QYCottage/BedrockTools\n"
        "Original author: RadiantByte\n"
        "License: MIT\n\n"
        + license_path.read_text(encoding="utf-8")
    )

    with tempfile.NamedTemporaryFile(
        prefix=archive_path.stem + ".", suffix=".tmp", dir=archive_path.parent, delete=False
    ) as tmp:
        temp_path = Path(tmp.name)

    try:
        with zipfile.ZipFile(archive_path, "r") as source, zipfile.ZipFile(
            temp_path, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9
        ) as target:
            if NOTICE_NAME in source.namelist():
                raise RuntimeError(f"{NOTICE_NAME} already exists in native package")
            for item in source.infolist():
                target.writestr(item, source.read(item.filename))
            target.writestr(NOTICE_NAME, notice)
        with zipfile.ZipFile(temp_path, "r") as check:
            if check.testzip() is not None or NOTICE_NAME not in check.namelist():
                raise RuntimeError("Native mod package verification failed")
        temp_path.replace(archive_path)
    finally:
        if temp_path.exists():
            temp_path.unlink()
    print(f"Added {NOTICE_NAME} to {archive_path}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
