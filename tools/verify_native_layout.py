#!/usr/bin/env python3
"""Fail the build early if the staged native libraries are incomplete or wrongly built.

Checks, for every lib in the jniLibs/<abi> directory given as argv[1]:
  * the required libraries exist
  * each is an ELF64 little-endian AArch64 shared object
  * every DT_NEEDED entry that is not a system library is satisfied by a staged library
"""
import struct
import sys
from pathlib import Path

REQUIRED = ["libmpv.so", "libplayer.so", "libc++_shared.so", "libavcodec.so",
            "libavformat.so", "libavutil.so", "libswresample.so", "libswscale.so"]
# libraries provided by the Android system image
SYSTEM = {"libc.so", "libm.so", "libdl.so", "liblog.so", "libandroid.so", "libEGL.so",
          "libGLESv2.so", "libGLESv3.so", "libOpenSLES.so", "libmediandk.so", "libz.so",
          "libnativewindow.so", "libaaudio.so", "libvulkan.so", "libjnigraphics.so",
          "libcamera2ndk.so", "libbinder_ndk.so", "libamidi.so", "libstdc++.so"}


def needed_and_machine(path):
    data = path.read_bytes()
    if data[:4] != b"\x7fELF":
        raise ValueError("not an ELF file")
    if data[4] != 2 or data[5] != 1:
        raise ValueError("not ELF64 little-endian")
    machine = struct.unpack_from("<H", data, 18)[0]
    shoff = struct.unpack_from("<Q", data, 0x28)[0]
    shentsize, shnum = struct.unpack_from("<HH", data, 0x3A)
    sections = []
    for i in range(shnum):
        off = shoff + i * shentsize
        name, typ, flags, addr, offset, size, link, info, align, entsize = struct.unpack_from("<IIQQQQIIQQ", data, off)
        sections.append((typ, offset, size, link, entsize))
    needed = []
    for typ, offset, size, link, entsize in sections:
        if typ != 6:  # SHT_DYNAMIC
            continue
        strtab_off = sections[link][1]
        for pos in range(offset, offset + size, 16):
            tag, val = struct.unpack_from("<qQ", data, pos)
            if tag == 0:
                break
            if tag == 1:  # DT_NEEDED
                end = data.index(b"\0", strtab_off + val)
                needed.append(data[strtab_off + val:end].decode())
    return needed, machine


def main():
    libdir = Path(sys.argv[1])
    errors = []
    present = {p.name for p in libdir.glob("*.so")}
    for lib in REQUIRED:
        if lib not in present:
            errors.append(f"missing required library: {lib}")
    for lib in sorted(present):
        try:
            needed, machine = needed_and_machine(libdir / lib)
        except Exception as exc:  # noqa: BLE001
            errors.append(f"{lib}: {exc}")
            continue
        if machine != 0xB7:  # EM_AARCH64
            errors.append(f"{lib}: machine type {machine:#x} is not AArch64")
        for dep in needed:
            if dep not in present and dep not in SYSTEM:
                errors.append(f"{lib}: needs {dep}, which is neither staged nor a known system library")
    if errors:
        print("native layout check FAILED:")
        for e in errors:
            print("  -", e)
        sys.exit(1)
    print(f"native layout check OK ({len(present)} libraries)")


if __name__ == "__main__":
    main()
