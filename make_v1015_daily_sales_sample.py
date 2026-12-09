#!/usr/bin/env python3
"""v1.0.15 candidate sample — Daily Sales screen, thin one-line table.
User 2026-12-10 ~01:55 (screenshot of Daily sales screen): 'I don't
quite like this display yet — uneven — and I want it thinner again.
Shrink the box by half, keep it in one line, neat and even, so it
looks like a little table when you look at it.'
His sketch:
  DECEMBER 2026
  6 KEYS           12 M              46,000 ks
  Dec 10, 2026 : 1 key  1m      5,000 ks
  Dec 9, 2026 : 5 keys  12 m  41,000 ks
Design: monthly card thinner (title + one totals line); each day row
ONE line with fixed table columns (date | keys | months | amount, all
rows aligned); values neon green, date white; Today pill + chevron
dropped per his sketch (he can ask them back). Real numbers from his
screenshot/sketch.
English only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_card = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 17)
f_row = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_val = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 14)
f_share = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 17)

BG = (8, 13, 8)
CARD = (30, 34, 38)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
DARK = (0, 0, 0)

W = 390
img = Image.new("RGB", (W, 480), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "Daily sales — thin table rows", font=f_title, fill=WHITE)
y = 46
d.text((16, y), "One line per row, columns aligned", font=f_lab, fill=LIME)
y += 28

# Columns (fixed x so every row lines up like a table).
# Measured widths at 14px bold: '6 KEYS' 55, '12 M' 38, '46,000 ks'
# 77 — keys 150 / months 218 / amount right 344 gives ~12px gaps.
C_DATE = 16    # date (day rows)
C_KEYS = 134   # keys (day rows) -> x=150
C_M = 202      # months (both) -> x=218
C_AMT = 344    # amount, right-aligned (same for monthly + day rows,
               # so the ks line aligns top-to-bottom; the chevron
               # takes the space to its right)


def amount(x_right, y0, text):
    w = d.textlength(text, font=f_val)
    d.text((x_right - w, y0), text, font=f_val, fill=LIME)


def chevron(cx, cy):
    # Small white '>' chevron, ~9px wide, ~14px tall.
    d.line([(cx, cy - 7), (cx + 8, cy), (cx, cy + 7)], fill=WHITE,
           width=2)


# ---- Monthly card (thinner: title + one totals line) ----
# Title is now 'TOTAL OF DECEMBER 2026' (user 01:57), and the totals
# sit in the SAME columns as the day rows below, so the key / M / ks
# lines align top-to-bottom.
mh = 76
d.rounded_rectangle([16, y, 374, y + mh], radius=16, fill=CARD)
d.text((32, y + 12), "TOTAL OF DECEMBER 2026", font=f_card, fill=WHITE)
d.text((C_KEYS + 16, y + 42), "6 KEYS", font=f_val, fill=LIME)
d.text((C_M + 16, y + 42), "12 M", font=f_val, fill=LIME)
amount(C_AMT, y + 42, "46,000 ks")
y += mh + 12

# ---- Day rows: one line each, small white chevron at the right
# (user 01:59) so the day detail can still be opened.
# Values in day rows are WHITE (user 02:02); only the TOTAL row
# keeps neon green values.
def day_row(y0, date, keys, months, amt):
    h = 52
    d.rounded_rectangle([16, y0, 374, y0 + h], radius=16, fill=CARD)
    d.text((32, y0 + 16), date, font=f_row, fill=WHITE)
    d.text((C_KEYS + 16, y0 + 16), keys, font=f_val, fill=WHITE)
    d.text((C_M + 16, y0 + 16), months, font=f_val, fill=WHITE)
    w = d.textlength(amt, font=f_val)
    d.text((C_AMT - w, y0 + 16), amt, font=f_val, fill=WHITE)
    chevron(356, y0 + h // 2)
    return y0 + h + 10


y = day_row(y, "Dec 10, 2026 :", "1 key", "1 M", "5,000 ks")
y = day_row(y, "Dec 9, 2026 :", "5 keys", "12 M", "41,000 ks")

# Share button (unchanged, for context)
d.rounded_rectangle([16, y + 8, 374, y + 60], radius=26, fill=LIME)
sw = d.textlength("Share", font=f_share)
d.text(((390 - sw) / 2, y + 24), "Share", font=f_share, fill=DARK)
y += 68

img = img.crop((0, 0, W, y + 6))
img.save("/home/hatch/workspace/khp-outline-manager/v1015-daily-sales-sample.png")
print("saved v1015-daily-sales-sample.png")
