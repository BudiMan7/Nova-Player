#!/usr/bin/env python3
"""Check MpvConstants.kt against include/mpv/client.h (and globals.h for NovaErrorCode).

Usage: verify_mpv_constants.py <path to client.h>
Exit status 1 and a list of mismatches if any constant differs or has no header counterpart.
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
KOTLIN = ROOT / "app/src/main/java/app/nova/player/mpv/MpvConstants.kt"
GLOBALS = ROOT / "app/src/main/jni/globals.h"

# Kotlin object -> header prefix
OBJECTS = {
    "MpvFormat": "MPV_FORMAT_",
    "MpvEvent": "MPV_EVENT_",
    "MpvEndFileReason": "MPV_END_FILE_REASON_",
    "MpvErrorCode": "MPV_ERROR_",
    "MpvLogLevel": "MPV_LOG_LEVEL_",
}


def parse_header(text):
    values = {}
    for m in re.finditer(r"\b(MPV_[A-Z0-9_]+)\s*=\s*(-?\d+)\b", text):
        values[m.group(1)] = int(m.group(2))
    return values


def parse_kotlin(text):
    objects = {}
    for m in re.finditer(r"object\s+(\w+)\s*\{(.*?)^\}", text, re.S | re.M):
        consts = {c.group(1): int(c.group(2))
                  for c in re.finditer(r"const val (\w+):\s*Int\s*=\s*(-?\d+)", m.group(2))}
        objects[m.group(1)] = consts
    return objects


def main():
    header = parse_header(Path(sys.argv[1]).read_text())
    kotlin = parse_kotlin(KOTLIN.read_text())
    errors = []
    checked = 0
    for obj, prefix in OBJECTS.items():
        for name, value in kotlin.get(obj, {}).items():
            key = prefix + name
            checked += 1
            if key not in header:
                errors.append(f"{obj}.{name}: {key} not found in header")
            elif header[key] != value:
                errors.append(f"{obj}.{name} = {value}, header says {header[key]}")
    # NovaErrorCode must match globals.h
    macros = {m.group(1): int(m.group(2)) for m in
              re.finditer(r"#define\s+NOVA_ERR_([A-Z_]+)\s+\((-?\d+)\)", GLOBALS.read_text())}
    for name, value in kotlin.get("NovaErrorCode", {}).items():
        checked += 1
        if name == "NATIVE_UNAVAILABLE" and name not in macros:
            errors.append("NovaErrorCode.NATIVE_UNAVAILABLE missing in globals.h")
        elif macros.get(name) != value:
            errors.append(f"NovaErrorCode.{name} = {value}, globals.h says {macros.get(name)}")
    if errors:
        print("constant check FAILED:")
        for e in errors:
            print("  -", e)
        sys.exit(1)
    print(f"constant check OK ({checked} constants)")


if __name__ == "__main__":
    main()
