#!/usr/bin/env python3
"""Patch one AArch64 ELF64 PT_INTERP entry without changing its load segments.

This is a build-time fixture helper, not a general-purpose ELF rewriter.
It appends the interpreter string on a page boundary and updates the existing
PT_INTERP program header. All bounds and ELF identity checks are strict.
"""
from __future__ import annotations

import argparse
import os
import pathlib
import stat
import struct
import tempfile

PT_INTERP = 3
PAGE_SIZE = 4096
ELF_HEADER_SIZE = 64
ELF64_PHDR_SIZE = 56
MACHINE_AARCH64 = 183


def patch(source: pathlib.Path, destination: pathlib.Path, interpreter: str) -> None:
    encoded = interpreter.encode("utf-8")
    if not interpreter.startswith("/") or b"\0" in encoded or not encoded:
        raise ValueError("interpreter must be a non-empty absolute path without NUL")
    if len(encoded) + 1 > 512:
        raise ValueError("interpreter path exceeds the zproot PT_INTERP limit")

    data = bytearray(source.read_bytes())
    if len(data) < ELF_HEADER_SIZE or data[:4] != b"\x7fELF":
        raise ValueError("source is not an ELF file")
    if data[4] != 2 or data[5] != 1:
        raise ValueError("source must be little-endian ELF64")
    machine = struct.unpack_from("<H", data, 18)[0]
    if machine != MACHINE_AARCH64:
        raise ValueError(f"source machine is {machine}, expected AArch64 ({MACHINE_AARCH64})")

    phoff = struct.unpack_from("<Q", data, 32)[0]
    phentsize = struct.unpack_from("<H", data, 54)[0]
    phnum = struct.unpack_from("<H", data, 56)[0]
    if phentsize != ELF64_PHDR_SIZE or phnum == 0 or phnum > 256:
        raise ValueError("unsupported or malformed ELF program-header table")
    phend = phoff + phentsize * phnum
    if phoff < ELF_HEADER_SIZE or phend > len(data):
        raise ValueError("program-header table extends beyond the file")

    matches: list[int] = []
    for index in range(phnum):
        offset = phoff + index * phentsize
        p_type = struct.unpack_from("<I", data, offset)[0]
        if p_type == PT_INTERP:
            matches.append(offset)
    if len(matches) != 1:
        raise ValueError(f"expected exactly one PT_INTERP segment, found {len(matches)}")

    phdr = matches[0]
    old_offset, old_size = struct.unpack_from("<QQ", data, phdr + 8)[0], struct.unpack_from("<Q", data, phdr + 32)[0]
    if old_size == 0 or old_size > 512 or old_offset + old_size > len(data):
        raise ValueError("existing PT_INTERP bounds are invalid")

    new_offset = (len(data) + PAGE_SIZE - 1) & ~(PAGE_SIZE - 1)
    if new_offset > (1 << 63) - len(encoded) - 1:
        raise ValueError("new PT_INTERP offset overflows")
    data.extend(b"\0" * (new_offset - len(data)))
    data.extend(encoded + b"\0")
    struct.pack_into("<Q", data, phdr + 8, new_offset)
    struct.pack_into("<Q", data, phdr + 32, len(encoded) + 1)
    struct.pack_into("<Q", data, phdr + 40, len(encoded) + 1)

    destination.parent.mkdir(parents=True, exist_ok=True)
    mode = stat.S_IMODE(source.stat().st_mode) | stat.S_IXUSR
    fd, temporary_name = tempfile.mkstemp(prefix=destination.name + ".", dir=destination.parent)
    try:
        with os.fdopen(fd, "wb") as output:
            output.write(data)
            output.flush()
            os.fsync(output.fileno())
        os.chmod(temporary_name, mode)
        os.replace(temporary_name, destination)
    finally:
        if os.path.exists(temporary_name):
            os.unlink(temporary_name)

    # Re-read the final header and assert the exact interpreter string.
    final = destination.read_bytes()
    final_offset = struct.unpack_from("<Q", final, phdr + 8)[0]
    final_size = struct.unpack_from("<Q", final, phdr + 32)[0]
    if final[final_offset : final_offset + final_size] != encoded + b"\0":
        raise RuntimeError("post-write PT_INTERP verification failed")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("source", type=pathlib.Path)
    parser.add_argument("destination", type=pathlib.Path)
    parser.add_argument("interpreter")
    args = parser.parse_args()
    patch(args.source, args.destination, args.interpreter)
    print(f"PT_INTERP patched and verified: {args.interpreter}")


if __name__ == "__main__":
    main()
