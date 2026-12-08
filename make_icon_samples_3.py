#!/usr/bin/env python3
"""Neon-green KHP Outline Manager icon samples, batch 3 (512x512 PNGs).
Latin letters only — Burmese renders as tofu in PIL here.
Icon 6: hexagon badge — neon hexagon outline, bold KHP inside, small key below
Icon 7: typographic — big bold KHP where the H crossbar IS a small key
"""
from PIL import Image, ImageDraw, ImageFont
import os

OUT = os.path.dirname(os.path.abspath(__file__))
NAVY = (18, 25, 69)          # #121945
NEON = (57, 255, 20)         # #39FF14

BOLD = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"

def font(size):
    return ImageFont.truetype(BOLD, size)

# ---------------------------------------------------------------- icon 6
def icon6():
    img = Image.new("RGB", (512, 512), NAVY)
    d = ImageDraw.Draw(img)
    # flat-top hexagon outline, centred (256, 256), circumradius 215
    hex_pts = [(471, 256), (363, 70), (149, 70), (41, 256), (149, 442), (363, 442)]
    d.line(hex_pts + [hex_pts[0]], fill=NEON, width=16, joint="curve")
    # bold KHP inside, upper-middle
    d.text((256, 210), "KHP", font=font(112), fill=NEON, anchor="mm")
    # small horizontal neon key beneath the letters, inside the hexagon
    d.ellipse([150, 306, 202, 358], outline=NEON, width=10)   # bow ring
    d.line([202, 332, 340, 332], fill=NEON, width=12)          # shaft
    d.rectangle([296, 332, 308, 354], fill=NEON)                # tooth 1
    d.rectangle([318, 332, 330, 350], fill=NEON)                # tooth 2
    img.save(os.path.join(OUT, "icon-neon-6-hexagon.png"))

# ---------------------------------------------------------------- icon 7
def icon7():
    img = Image.new("RGB", (512, 512), NAVY)
    d = ImageDraw.Draw(img)
    f = font(150)
    # letter advances + spacing
    wK = d.textlength("K", font=f)
    wH = d.textlength("H", font=f)
    wP = d.textlength("P", font=f)
    gap = 14
    total = wK + wH + wP + 2 * gap
    x0 = 256 - total / 2
    y_center = 210
    # K (text) and P (text)
    d.text((x0, y_center), "K", font=f, fill=NEON, anchor="lm")
    # cap top/bottom from the K's ink box
    kb = d.textbbox((x0, y_center), "K", font=f, anchor="lm")
    cap_top, cap_bot = kb[1], kb[3]
    # H drawn manually: two stems + key as crossbar
    h_left = x0 + wK + gap
    h_right = h_left + wH
    stem_w = 26
    d.rectangle([h_left + 2, cap_top, h_left + 2 + stem_w, cap_bot], fill=NEON)
    d.rectangle([h_right - 2 - stem_w, cap_top, h_right - 2, cap_bot], fill=NEON)
    mid_y = (cap_top + cap_bot) / 2
    # key shaft as the H crossbar
    d.line([h_left + 8, mid_y, h_right - 8, mid_y], fill=NEON, width=10)
    # bow ring on the left end of the crossbar
    d.ellipse([h_left - 6, mid_y - 20, h_left + 34, mid_y + 20],
              outline=NEON, width=8)
    # teeth hanging below the shaft, in the counter left of the right stem
    d.rectangle([h_right - 56, mid_y + 5, h_right - 44, mid_y + 24], fill=NEON)
    d.rectangle([h_right - 38, mid_y + 5, h_right - 26, mid_y + 19], fill=NEON)
    # P (text)
    d.text((h_right + gap, y_center), "P", font=f, fill=NEON, anchor="lm")
    # thin neon underline swoosh beneath KHP
    sw_y = cap_bot + 32
    d.line([x0 + 8, sw_y, x0 + total - 8, sw_y], fill=NEON, width=6)
    d.line([x0 + total - 8, sw_y, x0 + total + 14, sw_y - 14],
           fill=NEON, width=6)
    img.save(os.path.join(OUT, "icon-neon-7-h-key.png"))

icon6()
icon7()
print("done")
