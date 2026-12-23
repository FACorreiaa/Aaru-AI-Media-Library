"""AND-002: the Android launcher icon's three layers, cut from the same masters as the iPhone's.

Android masks an adaptive icon itself (circle, squircle, teardrop), so it takes layers, not a
tile. Each is 108 dp square; the launcher shows about the middle 72 and promises only the middle
66 dp circle, so everything that must be read sits inside that circle.

- background: the app icon's navy sky and blue glow, laid over the middle 72 dp and run on to the edge;
- foreground: the A-mark at the app icon's size on what is shown. The build that installs beside
  the App one says BETA under a smaller mark: the iPhone's band would be cut off by a round mask;
- monochrome: the foreground's shape alone, for themed icons.

    cd docs/brand && uv run --python 3.12 --with pillow python android_icon.py

Needs librsvg (`rsvg-convert`). Writes straight into aaru-android/app/src.
"""

import io
import math
import os
import re
import subprocess

from PIL import Image, ImageDraw, ImageFont

APP = "../../aaru-android/app/src"
DENSITIES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
LAYER, SHOWN, SAFE = 108, 72, 66  # dp
PX = 16  # pixels per dp while drawing
AMBER = (242, 166, 90, 255)  # tokens.json gold (dark), as the iPhone's BETA band


def layer(inner):
    """An SVG drawing in dp on the 108 dp layer, as an image."""
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {LAYER} {LAYER}">{inner}</svg>'
    px = str(LAYER * PX)
    done = subprocess.run(["rsvg-convert", "-w", px, "-h", px], input=svg.encode(), check=True, capture_output=True)
    return Image.open(io.BytesIO(done.stdout)).convert("RGBA")


def background():
    text = open("source/app-icon.svg").read()
    defs = re.search(r"<defs>.*?</defs>", text, re.S).group(0)
    # The tile is 1024 wide and is what the launcher shows; the sky's last colour runs on past it.
    s, off = SHOWN / 1024, (LAYER - SHOWN) / 2
    return layer(
        f'{defs}<g transform="translate({off},{off}) scale({s})">'
        '<rect x="-256" y="-256" width="1536" height="1536" fill="url(#sky)"/>'
        '<circle cx="512" cy="480" r="430" fill="url(#glow)"/></g>'
    ).convert("RGB")


def foreground(beta):
    text = open("source/a-mark.svg").read()
    w, h = (float(v) for v in re.search(r'viewBox="0 0 ([\d.]+) ([\d.]+)"', text).groups())
    inner = text[text.index(">", text.index("<svg")) + 1 : text.rindex("</svg>")]
    width = SHOWN * (0.50 if beta else 0.64)  # 0.64: owl_poster.icon's share of the tile
    s = width / w
    x, y = (LAYER - width) / 2, (LAYER - h * s) / 2 - (6.5 if beta else 0.7)
    img = layer(f'<g transform="translate({x},{y}) scale({s})">{inner}</g>')
    if beta:
        font = ImageFont.truetype("/System/Library/Fonts/SFNS.ttf", int(10.5 * PX))
        font.set_variation_by_axes([700])
        ImageDraw.Draw(img).text((LAYER * PX / 2, 72 * PX), "BETA", font=font, fill=AMBER, anchor="mm")
    return img


def check_safe(img, name):
    """Nothing that must be read may leave the circle every launcher shows."""
    alpha, c = img.getchannel("A"), LAYER * PX / 2
    pixels, far = alpha.load(), 0
    for y in range(0, alpha.height, 2):
        for x in range(0, alpha.width, 2):
            if pixels[x, y] > 32:
                far = max(far, math.hypot(x - c, y - c))
    if far > SAFE / 2 * PX:
        raise SystemExit(f"{name} reaches {far / PX:.1f} dp from the centre, past the {SAFE / 2} dp safe circle")


def monochrome(img):
    return Image.merge("RGBA", [Image.new("L", img.size, 255)] * 3 + [img.getchannel("A")])


def save(img, source_set, name):
    for density, scale in DENSITIES.items():
        folder = f"{APP}/{source_set}/res/mipmap-{density}"
        os.makedirs(folder, exist_ok=True)
        px = round(LAYER * scale)
        img.resize((px, px), Image.LANCZOS).save(f"{folder}/{name}.webp", lossless=True, method=6)


if __name__ == "__main__":
    save(background(), "main", "ic_launcher_background")
    for source_set, beta in (("main", False), ("prerelease", True)):
        art = foreground(beta)
        check_safe(art, source_set)
        save(art, source_set, "ic_launcher_foreground")
        save(monochrome(art), source_set, "ic_launcher_monochrome")
    print("done")
