#!/usr/bin/env python3
"""Sample 2 — Add key with preset buttons, like the KHP Panel photo.
Presets are his real selling tiers (1M 400GB 4,000 / 2M 1000GB 7,000 /
3M 1500GB 10,000 Ks); tap a preset -> key issued right away; presets
editable; Custom GB / expiry date / time below; Create key + Cancel.
390px wide.
"""
from PIL import Image, ImageDraw, ImageFont

W, H = 390, 858
DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_pre = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_price = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_ph = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_btn = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)

BG = (8, 13, 8)
BOX = (24, 33, 24)
SEL = (35, 75, 35)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
MUTED = (110, 120, 110)
DARKTXT = (0, 0, 0)
BORDER = (60, 70, 60)

img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)

d.text((14, 18), "Add key", font=f_title, fill=WHITE)
d.text((14, 48), "Test", font=f_sub, fill=GREY)

d.text((14, 86), "Preset", font=f_lab, fill=GREY)
presets = [("1M  •  400 GB", "4,000 Ks", True),
           ("2M  •  1000 GB", "7,000 Ks", False),
           ("3M  •  1500 GB", "10,000 Ks", False)]
y = 110
for label, price, sel in presets:
    fill = SEL if sel else BOX
    out = LIME if sel else BORDER
    d.rounded_rectangle([14, y, 376, y + 48], radius=12, fill=fill,
                        outline=out, width=2)
    d.text((28, y + 24), label, font=f_pre, fill=WHITE, anchor="lm")
    if sel:
        d.text((296, y + 24), "\u2713", font=f_pre, fill=LIME, anchor="mm")
    d.text((362, y + 24), price, font=f_price, fill=LIME, anchor="rm")
    y += 56

d.text((14, 286), "Custom", font=f_lab, fill=GREY)
fields = [("Custom GB", "e.g. 750", 310),
          ("Custom expiry date", "dd / mm / yyyy", 394),
          ("Custom expiry time", "", 478),
          ("Custom price", "e.g. 5000", 562)]
for label, ph, fy in fields:
    d.text((14, fy), label, font=f_lab, fill=GREY)
    d.rounded_rectangle([14, fy + 24, 376, fy + 72], radius=12, fill=BOX)
    if ph:
        d.text((28, fy + 48), ph, font=f_ph, fill=MUTED, anchor="lm")
    else:
        # dropdown chevron
        d.line([(348, fy + 42), (356, fy + 50)], fill=GREY, width=2)
        d.line([(356, fy + 50), (364, fy + 42)], fill=GREY, width=2)

# Credit box (like the Panel photo) — mark a key as credit
d.rounded_rectangle([14, 646, 376, 718], radius=12, fill=BOX,
                    outline=(120, 90, 200), width=1)
d.rounded_rectangle([28, 664, 52, 688], radius=4, fill=BG,
                    outline=GREY, width=2)
d.text((64, 676), "Credit \u2014 customer pays later", font=f_pre,
       fill=WHITE, anchor="lm")
d.text((64, 698), "Not counted as a sale until Paid.", font=f_sub,
       fill=GREY, anchor="lm")

by = 734
d.rounded_rectangle([14, by, 376, by + 52], radius=26, fill=LIME)
d.text((195, by + 26), "Create key", font=f_btn, fill=DARKTXT, anchor="mm")
cy = 798
d.rounded_rectangle([14, cy, 376, cy + 48], radius=24, fill=BG,
                    outline=BORDER, width=1)
d.text((195, cy + 24), "Cancel", font=f_btn, fill=WHITE, anchor="mm")

img.save("/home/hatch/workspace/khp-outline-manager/addkey-preset-sample.png")
print("saved addkey-preset-sample.png")
