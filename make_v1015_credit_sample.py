#!/usr/bin/env python3
"""v1.0.15 candidate sample — Unpaid Credit screen, neat like Sales.
User 2026-12-10 ~01:30 (screenshot of Credit ( Unpaid yet ) screen):
1. Date header 'Dec 9, 2026' in NEON GREEN.
2. Unpaid list neat like the other lists: rows in the Sales style —
   numbered, name + time + term + price aligned in columns.
3. Because the Paid button is there, make each row TWO lines:
   line 1 = the aligned row, line 2 = the Paid pill on its own line
   (right-aligned), so names never truncate.
4. (User 2026-12-10 ~01:36) On line 2, under the name, show the
   SERVER the credit key belongs to (e.g. SG-FREE), grey small text
   on the left, Paid pill on the right.
5. (User 2026-12-10 ~01:37) Server format: in PARENTHESES on its
   own line, aligned under the name — '1. AungThin' then
   '   ( SG-FREE )' indented under the name.
Real keys from his screenshot (AungThin / AungLin / HlaYe2, all
10000 ks = 3 M tier); times are layout examples only.
English only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 21)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_date = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_row = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_srv = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_paid = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)

BG = (8, 13, 8)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
DARK = (0, 0, 0)

W = 390
img = Image.new("RGB", (W, 560), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "Credit screen — neat like Sales", font=f_title,
       fill=WHITE)
y = 46
d.text((16, y), "Date green, rows aligned, Paid below",
       font=f_lab, fill=LIME)
y += 28

d.text((16, y), "Credit ( Unpaid yet )", font=f_title, fill=WHITE)
y += 40


def date_header(y0, text):
    d.text((16, y0), text, font=f_date, fill=LIME)
    return y0 + 30


def row(y0, num, name, time, term, price):
    d.text((16, y0), f"{num}. {name}", font=f_row, fill=WHITE)
    if time:
        d.text((140, y0), time, font=f_row, fill=WHITE)
    d.text((228, y0), term, font=f_row, fill=WHITE)
    pw = d.textlength(price, font=f_row)
    d.text((374 - pw, y0), price, font=f_row, fill=WHITE)
    return y0 + 26


def paid_line(y0, server):
    # Line 2: server in parentheses, indented to align under the NAME
    # (after the "1. " prefix), Paid pill on the right.
    name_x = 16 + d.textlength("1. ", font=f_row)
    # 1px left: the '(' glyph's ink sits 1px right of 'A' ink at the
    # same origin (measured), so shift left to make the visible
    # front edges line up exactly, as the user ordered.
    d.text((name_x - 1, y0 + 5), f"( {server} )", font=f_srv, fill=GREY)
    label = "Paid"
    tw = d.textlength(label, font=f_paid)
    x0, x1 = 374 - (tw + 28), 374
    d.rounded_rectangle([x0, y0, x1, y0 + 28], radius=14, fill=LIME)
    d.text((x0 + 14, y0 + 5), label, font=f_paid, fill=DARK)
    return y0 + 28 + 18


y = date_header(y, "Dec 9, 2026")
y = row(y, 1, "AungThin", "11:12 AM", "3 M", "10000ks")
y = paid_line(y, "SG-FREE")
y = row(y, 2, "AungLin", "11:12 AM", "3 M", "10000ks")
y = paid_line(y, "SG-FREE")
y = date_header(y, "Unknown date")
y = row(y, 1, "HlaYe2", "", "3 M", "10000ks")
y = paid_line(y, "JP-FREE")

img = img.crop((0, 0, W, y + 8))
img.save("/home/hatch/workspace/khp-outline-manager/v1015-credit-sample.png")
print("saved v1015-credit-sample.png")
