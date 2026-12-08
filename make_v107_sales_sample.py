#!/usr/bin/env python3
"""Sales detail sample for v1.0.7 (user 2026-12-09 01:17, revised 01:20, 01:26).
Per-key rows, creation order, numbered from 1 (first-issued = 1).
CUSTOM keys: NEVER show the word 'Custom' — show months if it matches
(1M/2M/3M) or the assigned days, e.g. '95 D' (rare, example only).
HEADER TOTALS (his proposal 01:26, bottom Total row removed):
title row shows 'Sales  5 keys  7 M + 95D  43000 ks' — total keys,
total months + total days, total ks. Columns aligned (M/D right-aligned,
amount right-aligned, 'ks' fixed). Dialog scrolls when many rows.
390px wide, dark + neon green. PNG only — no app code touched.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_dlg = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 18)
f_row = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_rowb = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_meta = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 12)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_close = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 14)

BG = (8, 13, 8)
BOX = (24, 33, 24)
DLG = (30, 42, 30)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
MUTED = (110, 120, 110)
BORDER = (60, 70, 60)

W, H = 390, 600
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)

# ---- dimmed JP-FREE list behind: header + search + one card below dialog ----
for yy in [26, 33, 40]:
    d.line([(16, yy), (34, yy)], fill=(70, 78, 70), width=2)
d.text((46, 22), "JP-FREE", font=f_title, fill=(90, 98, 90))
d.ellipse([46, 56, 56, 66], fill=(70, 90, 70))
d.text((62, 54), "Online \u2022 7 keys", font=f_sub, fill=(90, 98, 90))
d.rounded_rectangle([14, 88, 376, 132], radius=10, outline=(40, 48, 40),
                    width=1, fill=BOX)
d.text((52, 110), "Search keys or paste a key link\u2026", font=f_sub,
       fill=(90, 98, 90), anchor="lm")
d.rounded_rectangle([14, 500, 376, 586], radius=12, fill=(14, 19, 14))
d.text((28, 514), "ZawMinOo", font=f_rowb, fill=(120, 128, 120))
d.text((28, 552), "0 B used \u2022 No GB limit", font=f_meta,
       fill=(100, 108, 100))

# ---- Sales dialog ----
dx0, dy0, dx1 = 16, 150, 374
rows = [
    ("1. KoKo", "08:03 AM", "95 D", "12000"),
    ("2. KoHein", "07:00 PM", "1M", "7000"),
    ("3. MinWaiTiun", "07:05 PM", "2M", "10000"),
    ("4. Aung", "07:12 PM", "1M", "4000"),
    ("5. SinSin", "08:20 PM", "3M", "10000"),
]
row_h = 42
n_total = len(rows)
total_amt = sum(int(a) for _, _, _, a in rows)
dy1 = dy0 + 56 + n_total * row_h + 14 + 52
d.rounded_rectangle([dx0 + 4, dy0 + 4, dx1 + 4, dy1 + 4], radius=16,
                    fill=(0, 0, 0))
d.rounded_rectangle([dx0, dy0, dx1, dy1], radius=16, fill=DLG,
                    outline=BORDER, width=1)
# header: 'Sales' + totals on one line (his 01:26 layout, bottom Total gone)
hx = dx0 + 20
d.text((hx, dy0 + 16), "Sales", font=f_dlg, fill=WHITE)
hx += d.textlength("Sales", font=f_dlg) + 14
d.text((hx, dy0 + 20), f"{n_total} keys", font=f_row, fill=GREY)
hx += d.textlength(f"{n_total} keys", font=f_row) + 12
d.text((hx, dy0 + 20), "7 M + 95D", font=f_row, fill=WHITE)
hx += d.textlength("7 M + 95D", font=f_row) + 12
d.text((hx, dy0 + 20), f"{total_amt} ks", font=f_rowb, fill=LIME)
d.line([(dx0 + 20, dy0 + 50), (dx1 - 20, dy0 + 50)], fill=BORDER, width=1)
# columns: name left, time middle, term right-aligned (M/D letters line up),
# '=' fixed, amount right-aligned (digits line up), 'ks' fixed (lines up)
cx_name = dx0 + 20
cx_time = dx0 + 142
cx_term = dx0 + 242   # term right edge: M and D end here
cx_eq = dx0 + 250     # '=' left edge
cx_amt = dx0 + 302    # amount right edge
cx_ks = dx0 + 308     # 'ks' left edge
yy = dy0 + 64
for name, time, term, amt in rows:
    d.text((cx_name, yy), name, font=f_rowb, fill=WHITE)
    d.text((cx_time, yy), time, font=f_row, fill=GREY)
    d.text((cx_term, yy), term, font=f_row, fill=WHITE, anchor="ra")
    d.text((cx_eq, yy), "=", font=f_row, fill=GREY)
    d.text((cx_amt, yy), amt, font=f_row, fill=WHITE, anchor="ra")
    d.text((cx_ks, yy), "ks", font=f_row, fill=WHITE)
    yy += row_h
# scrollbar: rows area (no pinned Total any more)
d.rounded_rectangle([dx1 - 8, dy0 + 60, dx1 - 4, dy1 - 60], radius=2,
                    fill=(50, 58, 50))
d.rounded_rectangle([dx1 - 8, dy0 + 60, dx1 - 4, dy0 + 150], radius=2,
                    fill=MUTED)
d.text((dx1 - 20, dy1 - 34), "Close", font=f_close, fill=LIME, anchor="ra")
img.save("/home/hatch/workspace/khp-outline-manager/v107-sales-detail-sample.png")
print("saved v107-sales-detail-sample.png")
