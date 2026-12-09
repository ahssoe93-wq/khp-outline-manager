#!/usr/bin/env python3
"""v1.0.15 candidate sample — drawer header version placement.
User 2026-12-10 ~02:05 (screenshot of his drawer, v1.0.14 circled in
orange at the top-right in green): 'I don't like the version no.
written in green in that corner. Next to KHP Outline Manager, write
(v no.) in white or grey only.'
So: version moves from top-right green to inline after the title,
'(v1.0.14)' in GREY (my pick — white is the alternative). Real values
from his screenshot: JP-FREE 862.9 kB, SG-FREE 14.5 MB.
English only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_app = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_ver = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_srv = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 18)

BG = (8, 13, 8)
CARD = (30, 34, 38)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)

W = 390
img = Image.new("RGB", (W, 300), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "Drawer version — by the title", font=f_title,
       fill=WHITE)
y = 46
d.text((16, y), "Green corner version goes away", font=f_lab, fill=LIME)
y += 28

# Drawer header: title + grey (v1.0.14) inline, no top-right version.
d.rounded_rectangle([16, y, 374, y + 120], radius=16, fill=CARD)
title = "KHP Outline Manager"
tw = d.textlength(title, font=f_app)
d.text((32, y + 14), title, font=f_app, fill=WHITE)
d.text((32 + tw + 8, y + 19), "(v1.0.14)", font=f_ver, fill=GREY)
d.text((32, y + 58), "JP-FREE", font=f_srv, fill=WHITE)
tr = d.textlength("862.9 kB", font=f_srv)
d.text((358 - tr, y + 58), "862.9 kB", font=f_srv, fill=GREY)
d.text((32, y + 88), "SG-FREE", font=f_srv, fill=WHITE)
tr = d.textlength("14.5 MB", font=f_srv)
d.text((358 - tr, y + 88), "14.5 MB", font=f_srv, fill=GREY)
y += 120 + 6

img = img.crop((0, 0, W, y + 8))
img.save("/home/hatch/workspace/khp-outline-manager/v1015-drawer-version-sample.png")
print("saved v1015-drawer-version-sample.png")
