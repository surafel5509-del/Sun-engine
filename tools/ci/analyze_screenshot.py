#!/usr/bin/env python3
"""Analyze an Android screencap PNG without third-party dependencies.

Prints a short summary and exits non-zero when the framebuffer looks blank
(all pixels essentially black), which is what a stalled libGDX render loop
produces.

Usage: analyze_screenshot.py shot.png [--min-visible 0.02]
"""
import struct
import sys
import zlib


def read_png(path):
    with open(path, "rb") as fh:
        data = fh.read()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise SystemExit(f"{path}: not a PNG file")

    pos, width, height, depth, color_type, idat = 8, 0, 0, 0, 0, bytearray()
    interlace = 0
    while pos < len(data):
        (length,) = struct.unpack(">I", data[pos:pos + 4])
        ctype = data[pos + 4:pos + 8]
        payload = data[pos + 8:pos + 8 + length]
        if ctype == b"IHDR":
            width, height, depth, color_type, _, _, interlace = struct.unpack(">IIBBBBB", payload)
        elif ctype == b"IDAT":
            idat += payload
        elif ctype == b"IEND":
            break
        pos += 12 + length

    if depth != 8 or interlace != 0 or color_type not in (2, 6):
        raise SystemExit(
            f"{path}: unsupported PNG (depth={depth}, color={color_type}, interlace={interlace})"
        )
    bpp = 4 if color_type == 6 else 3
    raw = zlib.decompress(bytes(idat))
    return width, height, bpp, raw


def unfilter(width, height, bpp, raw):
    stride = width * bpp
    out = bytearray(stride * height)
    prev = bytearray(stride)
    pos = 0
    for y in range(height):
        ftype = raw[pos]
        pos += 1
        line = bytearray(raw[pos:pos + stride])
        pos += stride
        if ftype == 1:      # Sub
            for i in range(bpp, stride):
                line[i] = (line[i] + line[i - bpp]) & 0xFF
        elif ftype == 2:    # Up
            for i in range(stride):
                line[i] = (line[i] + prev[i]) & 0xFF
        elif ftype == 3:    # Average
            for i in range(stride):
                left = line[i - bpp] if i >= bpp else 0
                line[i] = (line[i] + ((left + prev[i]) >> 1)) & 0xFF
        elif ftype == 4:    # Paeth
            for i in range(stride):
                a = line[i - bpp] if i >= bpp else 0
                b = prev[i]
                c = prev[i - bpp] if i >= bpp else 0
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                line[i] = (line[i] + pr) & 0xFF
        elif ftype != 0:
            raise SystemExit(f"bad PNG filter type {ftype} on row {y}")
        out[y * stride:(y + 1) * stride] = line
        prev = line
    return out


def main(argv):
    if len(argv) < 2:
        raise SystemExit(__doc__)
    path = argv[1]
    min_visible = 0.02
    if "--min-visible" in argv:
        min_visible = float(argv[argv.index("--min-visible") + 1])

    width, height, bpp, raw = read_png(path)
    pixels = unfilter(width, height, bpp, raw)

    total = width * height
    visible = 0
    colors = set()
    luma_sum = 0
    # Sample every 4th pixel on big frames to stay fast
    step = 4 if total > 400_000 else 1
    sampled = 0
    for i in range(0, total, step):
        o = i * bpp
        r, g, b = pixels[o], pixels[o + 1], pixels[o + 2]
        sampled += 1
        luma_sum += (r * 299 + g * 587 + b * 114) // 1000
        if r + g + b > 24:
            visible += 1
        colors.add((r >> 3, g >> 3, b >> 3))

    ratio = visible / max(sampled, 1)
    mean = luma_sum / max(sampled, 1)
    print(f"image: {width}x{height} px")
    print(f"non-black pixels: {ratio * 100:.1f}%")
    print(f"distinct colors: {len(colors)}")
    print(f"mean brightness: {mean:.1f}/255")

    if ratio < min_visible or len(colors) <= 1:
        print("RESULT: BLANK - nothing was rendered")
        return 1
    print("RESULT: OK - the app rendered content")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
