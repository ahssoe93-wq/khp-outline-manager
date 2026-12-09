#!/usr/bin/env python3
"""v1.0.14 candidate sample — small gap between server groups.
User 2026-12-09 ~20:15: in the Daily Sales dialog, put a small blank
gap between the last row of one server group (JP-FREE) and the next
server sub-header (SG-FREE); 'just a little gap'.
Real Dec 9 numbers from his screenshots. English only (DejaVu has
no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_head = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_srv = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 14)
f_row = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)

BG = (8, 13, 8)
DIALOG = (38, 42, 48)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)

W = 390
img = Image.new("RGB", (W, 520), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "Gap between server groups", font=f_title, fill=WHITE)
y = 48
d.text((16, y), "Daily Sales dialog — gap before SG-FREE", font=f_lab,
       fill=LIME)
y += 26

dh = 330
d.rounded_rectangle([16, y, 374, y + dh], radius=18, fill=DIALOG)
hy = y + 18
x = 32
for text, col in [("DEC9  -  SALES", WHITE), ("  5 KEYS", LIME),
                  ("  12 M", LIME), ("  41000 KS", LIME)]:
    d.text((x, hy), text, font=f_head, fill=col)
    x += d.textlength(text, font=f_head)
sy = hy + 38
d.text((32, sy), "JP-FREE   •   3 keys   •   7 M   •   24000 ks",
       font=f_srv, fill=LIME)
sy += 30
for row in ["1.  AungZin      12:45 PM      2 M      7000ks",
            "2.  MOE            04:52 PM      3 M      10000ks",
            "3.  Goe             05:02 PM      2 M      7000ks"]:
    d.text((32, sy), row, font=f_row, fill=WHITE)
    sy += 28
# ---- THE GAP: one blank row between the groups ----
sy += 16
d.text((32, sy), "SG-FREE   •   2 keys   •   5 M   •   17000 ks",
       font=f_srv, fill=LIME)
sy += 30
for row in ["1.  HlaYe          02:18 PM      2 M      7000ks",
            "2.  HeinThuAung  05:58 PM   3 M      10000ks"]:
    d.text((32, sy), row, font=f_row, fill=WHITE)
    sy += 28
y += dh + 16

img = img.crop((0, 0, W, y + 6))
img.save("/home/hatch/workspace/khp-outline-manager/v1014-gap-sample.png")
print("saved v1014-gap-sample.png")
