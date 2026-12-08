#!/usr/bin/env python3
"""Neon-green KHP Outline Manager icon samples, batch 2 (512x512 PNGs).
Latin letters only — Burmese renders as tofu in PIL here.
Icon 4: circular badge — thick neon ring, bold KHP inside, small key below
Icon 5: big neon keyhole with KHP beneath
"""
from PIL import Image, ImageDraw, ImageFont
import os

OUT = os.path.dirname(os.path.abspath(__file__))
NAVY = (18, 25, 69)          # #121945
NEON = (57, 255, 20)         # #39FF14

BOLD = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"

def font(size):
    return ImageFont.truetype(BOLD, size)

# ---------------------------------------------------------------- icon 4
def icon4():
    img = Image.new("RGB", (512, 512), NAVY)
    d = ImageDraw.Draw(img)
    # thick neon ring (circle outline), centred
    d.ellipse([41, 41, 471, 471], outline=NEON, width=16)
    # bold KHP inside the ring, upper-middle
    d.text((256, 208), "KHP", font=font(118), fill=NEON, anchor="mm")
    # small horizontal neon key beneath the letters, inside the circle
    d.ellipse([148, 306, 200, 358], outline=NEON, width=10)   # bow ring
    d.line([200, 332, 340, 332], fill=NEON, width=12)          # shaft
    d.rectangle([296, 332, 308, 354], fill=NEON)                # tooth 1
    d.rectangle([318, 332, 330, 350], fill=NEON)                # tooth 2
    img.save(os.path.join(OUT, "icon-neon-4-circle.png"))

# ---------------------------------------------------------------- icon 5
def icon5():
    img = Image.new("RGB", (512, 512), NAVY)
    d = ImageDraw.Draw(img)
    # big neon keyhole: circle on top + tapered slot widening downward
    d.ellipse([166, 88, 346, 268], fill=NEON)
    d.polygon([(216, 210), (296, 210), (326, 388), (186, 388)], fill=NEON)
    # bold KHP beneath the keyhole
    d.text((256, 452), "KHP", font=font(66), fill=NEON, anchor="mm")
    img.save(os.path.join(OUT, "icon-neon-5-keyhole.png"))

icon4()
icon5()
print("done")
