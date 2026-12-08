#!/usr/bin/env python3
"""Neon-green KHP Outline Manager icon samples (512x512 PNGs).
Latin letters only — Burmese renders as tofu in PIL here.
Icon 1: key forming a bold K + KHP at base
Icon 2: KHP monogram in rounded-square neon outline + ghost key diagonal
Icon 3: neon shield with KHP cut out in navy + small key silhouette
"""
from PIL import Image, ImageDraw, ImageFont
import os

OUT = os.path.dirname(os.path.abspath(__file__))
NAVY = (18, 25, 69)          # #121945
NEON = (57, 255, 20)         # #39FF14
WHITE = (255, 255, 255)
GHOST = (57, 255, 20, 48)    # semi-transparent neon

BOLD = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"

def font(size):
    return ImageFont.truetype(BOLD, size)

# ---------------------------------------------------------------- icon 1
def icon1():
    img = Image.new("RGB", (512, 512), NAVY)
    d = ImageDraw.Draw(img)
    # key bow (ring) at top of the shaft
    d.ellipse([110, 60, 220, 170], fill=NEON)
    d.ellipse([133, 83, 197, 147], fill=NAVY)
    # shaft = vertical stem of the K
    d.line([165, 150, 165, 375], fill=NEON, width=52)
    # K arms
    d.line([180, 255, 350, 120], fill=NEON, width=52)
    d.line([180, 255, 350, 385], fill=NEON, width=52)
    # key teeth on the left side of the shaft tip
    d.rectangle([100, 316, 139, 332], fill=NEON)
    d.rectangle([108, 342, 139, 358], fill=NEON)
    # KHP at the base, white bold
    d.text((256, 448), "KHP", font=font(72), fill=WHITE, anchor="mm")
    img.save(os.path.join(OUT, "icon-neon-1-key-k.png"))

# ---------------------------------------------------------------- icon 2
def icon2():
    img = Image.new("RGBA", (512, 512), NAVY + (255,))
    d = ImageDraw.Draw(img)
    # ghost key crossing diagonally behind the letters (bottom-left -> top-right)
    d.ellipse([98, 348, 182, 432], outline=GHOST, width=22)
    d.line([168, 362, 372, 158], fill=GHOST, width=26)
    d.rectangle([330, 158, 344, 186], fill=GHOST)
    d.rectangle([352, 148, 366, 172], fill=GHOST)
    # rounded-square neon outline
    d.rounded_rectangle([30, 30, 482, 482], radius=72, outline=NEON, width=12)
    # bold KHP monogram
    d.text((256, 256), "KHP", font=font(148), fill=NEON, anchor="mm")
    # alpha-composite onto navy so the ghost key blends (convert("RGB") would drop alpha)
    base = Image.new("RGB", (512, 512), NAVY)
    base.paste(img, (0, 0), img)
    base.save(os.path.join(OUT, "icon-neon-2-monogram.png"))

# ---------------------------------------------------------------- icon 3
def icon3():
    img = Image.new("RGB", (512, 512), NAVY)
    d = ImageDraw.Draw(img)
    # neon shield
    shield = [(112, 105), (400, 105), (400, 275), (375, 350),
              (256, 445), (137, 350), (112, 275)]
    d.polygon(shield, fill=NEON)
    # KHP cut out in dark navy
    d.text((256, 215), "KHP", font=font(104), fill=NAVY, anchor="mm")
    # small navy key silhouette at the bottom of the shield
    d.ellipse([183, 318, 227, 362], outline=NAVY, width=10)
    d.line([227, 340, 318, 340], fill=NAVY, width=12)
    d.rectangle([282, 340, 294, 360], fill=NAVY)
    d.rectangle([302, 340, 314, 356], fill=NAVY)
    img.save(os.path.join(OUT, "icon-neon-3-key-shield.png"))

icon1()
icon2()
icon3()
print("done")
