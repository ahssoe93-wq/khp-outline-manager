#!/usr/bin/env python3
"""Daily Sales screen sample for v1.0.7 (user 2026-12-09 01:28).
Drawer item under 'All servers' -> this screen. Two days' worth:
  Dec 9, 2026 (Today): 5 keys, 7 M + 95D, 43,000 ks
    (same numbers as the Sales detail sample)
  Dec 8, 2026: 3 keys, 5 M, 22,000 ks
    (from his JP-FREE screenshot: 2M + 3M + Custom = 22,000 ks)
One row per day, newest first; tap a day -> that day's per-server +
per-key detail (same format as the Sales dialog).
390px wide, dark + neon green. PNG only — no app code touched.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_date = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_row = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_rowb = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_badge = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 11)

BG = (8, 13, 8)
CARD = (20, 28, 20)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
MUTED = (110, 120, 110)
BORDER = (60, 70, 60)

W, H = 390, 560
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)

# top bar: back arrow + title
d.text((16, 24), "\u2190", font=f_title, fill=WHITE)
d.text((52, 24), "Daily sales", font=f_title, fill=WHITE)

def day_card(y, date, badge, keys, term, amt):
    d.rounded_rectangle([14, y, 376, y + 96], radius=12, fill=CARD,
                        outline=BORDER, width=1)
    d.text((30, y + 16), date, font=f_date, fill=WHITE)
    if badge:
        bw = d.textlength(badge, font=f_badge) + 16
        d.rounded_rectangle([376 - 46 - bw, y + 16, 376 - 46, y + 38],
                            radius=11, fill=(38, 90, 40))
        d.text((376 - 46 - bw / 2, y + 27), badge, font=f_badge,
               fill=LIME, anchor="mm")
    d.text((360, y + 27), "\u203a", font=f_title, fill=MUTED, anchor="mm")
    # totals line: keys | term | amount
    tx = 30
    d.text((tx, y + 56), keys, font=f_row, fill=GREY)
    tx += d.textlength(keys, font=f_row) + 12
    d.text((tx, y + 56), term, font=f_row, fill=WHITE)
    tx += d.textlength(term, font=f_row) + 12
    d.text((tx, y + 56), amt, font=f_rowb, fill=LIME)

day_card(88, "Dec 9, 2026", "Today", "5 keys", "7 M + 95D", "43,000 ks")
day_card(200, "Dec 8, 2026", None, "3 keys", "5 M", "22,000 ks")

img.save("/home/hatch/workspace/khp-outline-manager/v107-daily-sales-sample.png")
print("saved v107-daily-sales-sample.png")
