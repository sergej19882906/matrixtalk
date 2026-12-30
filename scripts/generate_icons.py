#!/usr/bin/env python3
"""Regenerate all platform app icons (Android, Desktop, store) from the SVG
masters in branding/icons/.

Runs locally and on GitHub Actions (.github/workflows/generate-icons.yml):
    python scripts/generate_icons.py

Requires: cairosvg, Pillow, and the Inter font (apt: fonts-inter).
"""
import struct
from pathlib import Path

import cairosvg
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
MASTER = ROOT / "branding" / "icons" / "mt-icon.svg"
SQUARE = ROOT / "branding" / "icons" / "mt-icon-square.svg"
FOREGROUND = ROOT / "branding" / "icons" / "mt-foreground.svg"

RES = ROOT / "app" / "src" / "main" / "res"
DRAWABLE = RES / "drawable"
GENERATED = ROOT / "icons" / "generated"
ICONS = ROOT / "icons"
BRANDING = ROOT / "branding"

# Android: launcher icon base 48dp, adaptive canvas 108dp.
DENSITIES = {"mdpi": 1.0, "hdpi": 1.5, "xhdpi": 2.0, "xxhdpi": 3.0, "xxxhdpi": 4.0}
DESKTOP_SIZES = [16, 32, 48, 64, 128, 256, 512, 1024]


def render(svg: Path, size: int, out: Path) -> None:
    out.parent.mkdir(parents=True, exist_ok=True)
    cairosvg.svg2png(url=str(svg), write_to=str(out),
                     output_width=size, output_height=size)


def make_round(square_png: Path, size: int, out: Path) -> None:
    img = Image.open(square_png).convert("RGBA")
    img = img.resize((size, size), Image.LANCZOS)
    ss = size * 4
    mask = Image.new("L", (ss, ss), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, ss - 1, ss - 1), fill=255)
    img.putalpha(mask.resize((size, size), Image.LANCZOS))
    img.save(out)


def build_icns(pngs: dict, out: Path) -> None:
    """Assemble a macOS .icns from PNG chunks (Apple ICNS format)."""
    chunks = b""
    for typ, data in pngs.items():
        chunks += typ.encode("ascii") + struct.pack(">I", len(data) + 8) + data
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_bytes(b"icns" + struct.pack(">I", len(chunks) + 8) + chunks)


def main() -> None:
    written = []

    # --- Desktop / store set: square rounded tiles ---
    for s in DESKTOP_SIZES:
        render(MASTER, s, GENERATED / f"matrixtalk-telegram-{s}.png")
        written.append(f"matrixtalk-telegram-{s}.png")
    render(MASTER, 1024, BRANDING / "icon-1024.png")
    written.append("branding/icon-1024.png")

    # Windows .ico
    Image.open(GENERATED / "matrixtalk-telegram-256.png").save(
        ICONS / "windows.ico",
        sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)],
    )
    written.append("icons/windows.ico")

    # Linux
    Image.open(GENERATED / "matrixtalk-telegram-256.png").save(ICONS / "linux.png")
    written.append("icons/linux.png")

    # macOS .icns
    png = {s: (GENERATED / f"matrixtalk-telegram-{s}.png").read_bytes()
           for s in (32, 64, 128, 256, 512, 1024)}
    build_icns({"ic11": png[32], "ic12": png[64], "ic07": png[128],
                "ic14": png[256], "ic08": png[256], "ic09": png[512],
                "ic10": png[1024]}, ICONS / "macos.icns")
    written.append("icons/macos.icns")

    # --- Android: adaptive layers + legacy mipmaps ---
    legacy_xml = DRAWABLE / "ic_launcher_foreground.xml"
    if legacy_xml.exists():
        legacy_xml.unlink()
        written.append("(deleted) drawable/ic_launcher_foreground.xml")
    # Adaptive layers live in drawable (density-less is fine for PNG at 432px).
    render(SQUARE, 432, DRAWABLE / "ic_launcher_background.png")
    render(FOREGROUND, 432, DRAWABLE / "ic_launcher_foreground.png")
    written.append("drawable/ic_launcher_background.png")
    written.append("drawable/ic_launcher_foreground.png")
    render(MASTER, 512, DRAWABLE / "play_store_512.png")
    written.append("drawable/play_store_512.png")

    for d, f in DENSITIES.items():
        mip = RES / f"mipmap-{d}"
        base = round(48 * f)
        canvas = round(108 * f)
        render(MASTER, base, mip / "ic_launcher.png")
        make_round(mip / "ic_launcher.png", base, mip / "ic_launcher_round.png")
        render(SQUARE, canvas, mip / "ic_launcher_background.png")
        render(FOREGROUND, canvas, mip / "ic_launcher_foreground.png")
        written.append(f"mipmap-{d}/ (48dp={base}px, canvas={canvas}px)")

    print("Regenerated icons:")
    for w in written:
        print("  - " + w)


if __name__ == "__main__":
    main()
