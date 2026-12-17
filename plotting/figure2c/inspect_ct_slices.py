"""Render every axial (XY) CT slice from the wound-healing input.

Open in VS Code and click Run. No third-party packages required.
"""
from pathlib import Path
import math
import struct
import zlib

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "patientData" / "example.txt"
OUTPUT = ROOT / "plots" / "figure2C" / "ct_slices.png"
SCALE = 8
COLUMNS = 5
MARGIN = 12
LABEL_HEIGHT = 22


def png_write(path, width, height, pixels):
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xffffffff)
    scanlines = b"".join(b"\x00" + pixels[y * width * 3:(y + 1) * width * 3] for y in range(height))
    payload = b"\x89PNG\r\n\x1a\n"
    payload += chunk(b"IHDR", struct.pack(">2I5B", width, height, 8, 2, 0, 0, 0))
    payload += chunk(b"IDAT", zlib.compress(scanlines, 6))
    payload += chunk(b"IEND", b"")
    path.write_bytes(payload)


# Tiny 5x7 bitmap digits for labeling the slices without plotting dependencies.
DIGITS = {
    "0": ("111", "101", "101", "101", "101", "101", "111"),
    "1": ("010", "110", "010", "010", "010", "010", "111"),
    "2": ("111", "001", "001", "111", "100", "100", "111"),
    "3": ("111", "001", "001", "111", "001", "001", "111"),
    "4": ("101", "101", "101", "111", "001", "001", "001"),
    "5": ("111", "100", "100", "111", "001", "001", "111"),
    "6": ("111", "100", "100", "111", "101", "101", "111"),
    "7": ("111", "001", "001", "001", "001", "001", "001"),
    "8": ("111", "101", "101", "111", "101", "101", "111"),
    "9": ("111", "101", "101", "111", "001", "001", "111"),
}


def main():
    # Original Kotlin loader: first 3 entries are z,y,x, followed by x*y*z
    # CT voxels in z-major, y-middle, x-fastest order. A second TIFF volume follows.
    with SOURCE.open(encoding="utf-8") as handle:
        values = (part for line in handle for part in line.replace(",", " ").split())
        zdim, ydim, xdim = (int(float(next(values))) for _ in range(3))
        n = xdim * ydim * zdim
        ct = [float(next(values)) for _ in range(n)]

    columns = min(COLUMNS, zdim)
    rows = math.ceil(zdim / columns)
    tile_w, tile_h = xdim * SCALE, ydim * SCALE
    width = columns * (tile_w + MARGIN) + MARGIN
    height = rows * (tile_h + LABEL_HEIGHT + MARGIN) + MARGIN
    pixels = bytearray([245] * (width * height * 3))

    def set_rgb(x, y, rgb):
        offset = (y * width + x) * 3
        pixels[offset:offset + 3] = bytes(rgb)

    for z in range(zdim):
        col, row = z % columns, z // columns
        left = MARGIN + col * (tile_w + MARGIN)
        top = MARGIN + row * (tile_h + LABEL_HEIGHT + MARGIN)
        for y in range(ydim):
            for x in range(xdim):
                hu = ct[(z * ydim + y) * xdim + x]
                shade = round(255 * max(0.0, min(1.0, (hu + 1000) / 1100)))
                # HAL UIGrid displays y increasing upward.
                for dy in range(SCALE):
                    for dx in range(SCALE):
                        set_rgb(left + x * SCALE + dx,
                                top + (ydim - 1 - y) * SCALE + dy,
                                (shade, shade, shade))
        label = str(z)
        for digit_index, digit in enumerate(label):
            for py, bits in enumerate(DIGITS[digit]):
                for px, bit in enumerate(bits):
                    if bit == "1":
                        for sy in range(2):
                            for sx in range(2):
                                set_rgb(left + digit_index * 9 + px * 2 + sx,
                                        top + tile_h + 4 + py * 2 + sy,
                                        (25, 25, 25))

    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    png_write(OUTPUT, width, height, pixels)
    print(f"Rendered {zdim} axial XY slices ({xdim}x{ydim}) to {OUTPUT}")


if __name__ == "__main__":
    main()
