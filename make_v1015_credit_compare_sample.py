#!/usr/bin/env python3
"""v1.0.15 candidate sample — server placement A vs B, all-white rows.
User 2026-12-10 ~01:40: 'Under the name vs in front of Paid — which
placement looks better?' + 'Write the lists in white; name, created
time, M etc. like Sales.'
A: server under the name (current) — '( SG-FREE )' aligned under the
   name, Paid pill right.
B: server right in front of Paid — '( SG-FREE )' immediately left of
   the Paid pill, line 2 left empty.
Both versions: rows ALL WHITE like Sales (name + created time +
'3 M' term + price); the server line is white too now.
Real keys from his screenshot; times are layout examples only.
English only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_date = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_row = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_srv = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_paid = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)

BG = (8, 13, 8)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
DARK = (0, 0, 0)

W = 390
img = Image.new("RGB", (W, 640), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "Server placement — A vs B", font=f_title, fill=WHITE)
y = 46


def date_header(y0):
    d.text((16, y0), "Dec 9, 2026", font=f_date, fill=LIME)
    return y0 + 30


def row(y0, num, name, time, term, price):
    d.text((16, y0), f"{num}. {name}", font=f_row, fill=WHITE)
    if time:
        d.text((140, y0), time, font=f_row, fill=WHITE)
    d.text((228, y0), term, font=f_row, fill=WHITE)
    pw = d.textlength(price, font=f_row)
    d.text((374 - pw, y0), price, font=f_row, fill=WHITE)
    return y0 + 26


def paid_pill(y0):
    label = "Paid"
    tw = d.textlength(label, font=f_paid)
    x0, x1 = 374 - (tw + 28), 374
    d.rounded_rectangle([x0, y0, x1, y0 + 28], radius=14, fill=LIME)
    d.text((x0 + 14, y0 + 5), label, font=f_paid, fill=DARK)
    return x0  # left edge of the pill


def line2_a(y0, server):
    # A: server under the name (aligned with 'A', 1px ink correction).
    name_x = 16 + d.textlength("1. ", font=f_row) - 1
    d.text((name_x, y0 + 5), f"( {server} )", font=f_srv, fill=WHITE)
    paid_pill(y0)
    return y0 + 28 + 16


def line2_b(y0, server):
    # B: server right in front of the Paid pill.
    pill_x0 = paid_pill(y0)
    sw = d.textlength(f"( {server} )", font=f_srv)
    d.text((pill_x0 - 8 - sw, y0 + 5), f"( {server} )", font=f_srv,
           fill=WHITE)
    return y0 + 28 + 16


d.text((16, y), "A: under the name", font=f_lab, fill=LIME)
y += 26
y = date_header(y)
y = row(y, 1, "AungThin", "11:12 AM", "3 M", "10000ks")
y = line2_a(y, "SG-FREE")
y = row(y, 2, "AungLin", "11:12 AM", "3 M", "10000ks")
y = line2_a(y, "SG-FREE")

y += 10
d.text((16, y), "B: in front of Paid", font=f_lab, fill=WHITE)
y += 26
y = date_header(y)
y = row(y, 1, "AungThin", "11:12 AM", "3 M", "10000ks")
y = line2_b(y, "SG-FREE")
y = row(y, 2, "AungLin", "11:12 AM", "3 M", "10000ks")
y = line2_b(y, "SG-FREE")

img = img.crop((0, 0, W, y + 8))
img.save("/home/hatch/workspace/khp-outline-manager/v1015-credit-compare-sample.png")
print("saved v1015-credit-compare-sample.png")
