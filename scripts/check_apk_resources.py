"""Verify Android's resource-table packaging requirements in a built APK."""
import struct
import sys
import zipfile
from pathlib import Path


def check_apk(path):
    with zipfile.ZipFile(path) as apk:
        resources = [entry for entry in apk.infolist() if entry.filename == "resources.arsc"]
        if len(resources) != 1:
            raise ValueError("APK must contain exactly one resources.arsc")
        entry = resources[0]
        if entry.compress_type != zipfile.ZIP_STORED:
            raise ValueError("resources.arsc must be uncompressed")
        with Path(path).open("rb") as source:
            source.seek(entry.header_offset)
            header = source.read(30)
        if len(header) != 30:
            raise ValueError("Invalid resources.arsc local header")
        signature, *fields = struct.unpack("<IHHHHHIIIHH", header)
        if signature != 0x04034B50:
            raise ValueError("Invalid resources.arsc local header")
        data_offset = entry.header_offset + 30 + fields[-2] + fields[-1]
        if data_offset % 4:
            raise ValueError("resources.arsc must be aligned on a 4-byte boundary")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("Usage: check_apk_resources.py APK")
    try:
        check_apk(sys.argv[1])
    except (OSError, ValueError, zipfile.BadZipFile) as error:
        raise SystemExit(f"APK resource check failed: {error}") from error
    print("APK resource table is uncompressed and aligned")
