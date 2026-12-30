#!/usr/bin/env python3
"""Writes the two pictures capture-pictures.yaml picks into the folder it is given: photo.png and tall.png."""

import struct
import sys
import zlib
from pathlib import Path


def png(width, height):
    rows = b"".join(b"\0" + bytes([y * 255 // height, 90, 200 - y * 150 // height]) * width for y in range(height))

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    head = struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", head) + chunk(b"IDAT", zlib.compress(rows)) + chunk(b"IEND", b"")


folder = Path(sys.argv[1])
(folder / "photo.png").write_bytes(png(2400, 1800))
(folder / "tall.png").write_bytes(png(1080, 4800))
