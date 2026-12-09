#!/usr/bin/env python3
"""v1.0.14 candidate sample — neon green values + spaced header.
User 2026-12-09 ~20:12 (screenshots 1+2): 'I want to use Neon green
for these values' + 'fix a little, space them out, don't bunch them.'
- Drawer Today subtitles (photo 1, circled): currently grey — the
  VALUES (5 keys, 41,000 ks / 2 keys, 20,000 ks) go neon green,
  'Today:' stays grey, wider gaps around the dot.
- Daily Sales dialog header (photo 2, circled): currently only the
  amount is green — ALL values go green (5 KEYS, 12 M, 41000 KS),
  'DEC9 - SALES' stays white, wider gaps between parts.
- Per-server sub-headers (photo 2, circled): already all green —
  keep green, just space the parts out more.
Real numbers from his screenshots (Dec 9). English only (DejaVu
has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_row = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_head = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_srv = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 14)

BG = (8, 13, 8)
DIALOG = (38, 42, 48)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
DIM = (120, 128, 120)

W = 390
img = Image.new("RGB", (W, 560), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "Neon green values, spaced out", font=f_title, fill=WHITE)
y = 48


def today_line(y0, label, keys, amount):
    d.text((16, y0), label, font=f_row, fill=WHITE)
    d.text((16, y0 + 30), "Today:", font=f_sub, fill=GREY)
    x = 16 + d.textlength("Today:  ", font=f_sub)
    d.text((x, y0 + 30), keys, font=f_sub, fill=LIME)
    x += d.textlength(keys + "   •   ", font=f_sub)
    d.text((x, y0 + 30), amount, font=f_sub, fill=LIME)
    return y0 + 58


d.text((16, y), "Drawer — Today values in neon green", font=f_lab,
       fill=LIME)
y += 26
y = today_line(y, "Daily Sales ( Paid )", "5 keys", "41,000 ks")
y = today_line(y, "Credit ( Unpaid yet )", "2 keys", "20,000 ks")
y += 14

# ---- Daily Sales dialog header ----
d.text((16, y), "Daily Sales dialog — header + server lines", font=f_lab,
       fill=LIME)
y += 26
dh = 150
d.rounded_rectangle([16, y, 374, y + dh], radius=18, fill=DIALOG)
hy = y + 18
# Header: labels white, values lime, wide gaps between parts.
x = 32
for text, col in [("DEC9  -  SALES", WHITE), ("  5 KEYS", LIME),
                  ("  12 M", LIME), ("  41000 KS", LIME)]:
    d.text((x, hy), text, font=f_head, fill=col)
    x += d.textlength(text, font=f_head)
# Per-server lines: all lime, wide gaps.
sy = hy + 36
for srv, keys, months, amt in [("JP-FREE", "3 keys", "7 M", "24000 ks"),
                               ("SG-FREE", "2 keys", "5 M", "17000 ks")]:
    line = f"{srv}   •   {keys}   •   {months}   •   {amt}"
    d.text((32, sy), line, font=f_srv, fill=LIME)
    sy += 30
# One sales row, kept as-is for scale.
d.text((32, sy + 6), "1.  AungZin      12:45 PM      2 M      7000ks",
       font=f_sub, fill=WHITE)
y += dh + 16

img = img.crop((0, 0, W, y + 6))
img.save("/home/hatch/workspace/khp-outline-manager/v1014-neon-values-sample.png")
print("saved v1014-neon-values-sample.png")
