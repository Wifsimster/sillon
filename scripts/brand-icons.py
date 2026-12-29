#!/usr/bin/env python3
"""Draws the Windows icons, the logo SVGs, the store icon and the installer images.

Run from anywhere: python3 scripts/brand-icons.py (needs Pillow).
"""
import io
import struct
from math import cos, pi, sin
from pathlib import Path
from typing import NamedTuple

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
ICONS = ROOT / "desktop/icons"
VINYL, SLEEVE, LABEL = "#15120F", "#F6EFE4", "#E8A33D"
VIEWPORT, CENTER, CORNER = 108, 54, 24


class Mark(NamedTuple):
    outer: float
    inner: float
    turns: float
    stroke: float
    label: float
    hole: float


# The logo's own proportions, enlarged to fill a tile that no launcher mask crops.
FULL = Mark(outer=43.4, inner=21.7, turns=2.75, stroke=3.64, label=15.4, hole=3.36)
# Below 64 px the 2.75 turns blur into grey: fewer, thicker turns stay readable.
MEDIUM = Mark(outer=43.5, inner=25, turns=1.75, stroke=5.6, label=16, hole=3.6)
SMALL = Mark(outer=43.5, inner=29, turns=1.15, stroke=7.4, label=18, hole=0)

ICO_SIZES = (16, 20, 24, 32, 40, 48, 64, 128, 256)
WINDOW_SIZES = (16, 20, 24, 32, 40, 48, 64, 128, 256)


def mark_for(size):
    return SMALL if size <= 24 else MEDIUM if size <= 48 else FULL


def spiral(mark, steps=220):
    for i in range(steps + 1):
        t = i / steps
        a = -pi / 3 + t * mark.turns * 2 * pi
        r = mark.outer - (mark.outer - mark.inner) * t
        yield CENTER + r * cos(a), CENTER + r * sin(a)


def tile(size, mark, background=VINYL, groove=SLEEVE, corner=CORNER):
    big = size * max(4, 2048 // size)
    k = big / VIEWPORT
    mask = Image.new("L", (big, big), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, big - 1, big - 1), corner * k, fill=255)
    image = Image.new("RGB", (big, big), background)
    draw = ImageDraw.Draw(image)

    def dot(x, y, r, fill):
        draw.ellipse(((x - r) * k, (y - r) * k, (x + r) * k, (y + r) * k), fill=fill)

    for x, y in spiral(mark, 4000):
        dot(x, y, mark.stroke / 2, groove)
    dot(CENTER, CENTER, mark.label, LABEL)
    if mark.hole:
        dot(CENTER, CENTER, mark.hole, background)
    # Colour and alpha are scaled apart, so the corners keep no dark or light fringe.
    image = image.resize((size, size), Image.Resampling.BOX)
    image.putalpha(mask.resize((size, size), Image.Resampling.BOX))
    return image


def svg(mark, background, groove):
    path = " ".join(f"{'L' if i else 'M'}{x:.2f},{y:.2f}" for i, (x, y) in enumerate(spiral(mark)))
    return f"""<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="0 0 108 108">
  <rect width="108" height="108" rx="{CORNER}" fill="{background}"/>
  <path d="{path}" fill="none" stroke="{groove}" stroke-width="{mark.stroke}" stroke-linecap="round" stroke-linejoin="round"/>
  <circle cx="54" cy="54" r="{mark.label}" fill="{LABEL}"/>
  <circle cx="54" cy="54" r="{mark.hole}" fill="{background}"/>
</svg>
"""


def dib(image):
    """A 32-bit bitmap entry, which every Windows version reads at small sizes."""
    w, h = image.size
    pixels = image.transpose(Image.Transpose.FLIP_TOP_BOTTOM).tobytes("raw", "BGRA")
    and_mask = bytes(((w + 31) // 32) * 4 * h)
    return struct.pack("<IiiHHIIiiII", 40, w, h * 2, 1, 32, 0, len(pixels), 0, 0, 0, 0) + pixels + and_mask


def png(image):
    out = io.BytesIO()
    image.save(out, "PNG", optimize=True)
    return out.getvalue()


def ico(images):
    entries, data = b"", b""
    offset = 6 + 16 * len(images)
    for image in images:
        size = image.width
        blob = png(image) if size >= 256 else dib(image)
        entries += struct.pack("<BBBBHHII", size % 256, size % 256, 0, 0, 1, 32, len(blob), offset + len(data))
        data += blob
    return struct.pack("<HHH", 0, 1, len(images)) + entries + data


def main():
    ICONS.joinpath("sillon.ico").write_bytes(ico([tile(s, mark_for(s)) for s in reversed(ICO_SIZES)]))
    tile(512, FULL).save(ICONS / "sillon.png", optimize=True)
    for s in WINDOW_SIZES:
        tile(s, mark_for(s)).save(ICONS / f"sillon-{s}.png", optimize=True)

    dark = svg(FULL, VINYL, SLEEVE)
    (ROOT / "docs/logo.svg").write_text(dark)
    (ROOT / "docs/brand/logo.svg").write_text(dark)
    (ROOT / "docs/brand/logo-light.svg").write_text(svg(FULL, SLEEVE, VINYL))
    tile(512, FULL, corner=0).save(ROOT / "docs/store-assets/icon-512.png", optimize=True)

    banner = Image.new("RGB", (493, 58), "white")
    small = tile(46, MEDIUM, SLEEVE, VINYL)
    banner.paste(small, (441, 6), small)
    banner.save(ROOT / "desktop/installer/banner.bmp")
    dialog = Image.new("RGB", (493, 312), "white")
    dialog.paste(VINYL, (0, 0, 164, 312))
    large = tile(140, FULL, corner=0)
    dialog.paste(large, (12, 86))
    dialog.save(ROOT / "desktop/installer/dialog.bmp")


if __name__ == "__main__":
    main()
