#!/usr/bin/env python3
"""v1.0.10 candidate sample — BIG Sales/Credit dialog headers + white rows.
User 2026-12-09 ~11:25 (screenshots): still dislikes the list layout,
terms (M) missing from rows, header too small/bunched, rows grey = unreadable.
His exact example: header 'DEC9 - SALES 2 KEYS 6 M 20000 KS' (BIG, spaced,
not bunched); row '1. SawSG 11:12 AM 3 M 10000ks' in WHITE, no '='.
Real values from his 11:25 screenshots (JP-FREE, paid-credit sales 11:12 AM):
Saw-SG 3M 10000ks, SeinToe-SG 3M 10000ks, total 2 keys 6 M 20000 ks.
Credit dialog follows the same pattern (aaa-JP 3M 10000ks + Paid).
390px wide, dark + neon green. PNG only — no app code touched.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_hdr = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 17)
f_row = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_rowb = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_paid = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_close = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 14)

BG = (8, 13, 8)
DLG = (30, 42, 30)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
BORDER = (60, 70, 60)
DARK = (0, 0, 0)

W, H = 390, 500
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)


def sales_dialog(dx0, dy0, dx1, dy1, header_white, header_lime, rows,
                 paid=False):
    d.rounded_rectangle([dx0 + 4, dy0 + 4, dx1 + 4, dy1 + 4], radius=16,
                        fill=DARK)
    d.rounded_rectangle([dx0, dy0, dx1, dy1], radius=16, fill=DLG,
                        outline=BORDER, width=1)
    # BIG header, one line, spaced parts — amount in lime
    hx = dx0 + 16
    hy = dy0 + 16
    d.text((hx, hy), header_white, font=f_hdr, fill=WHITE)
    hx += d.textlength(header_white, font=f_hdr) + 6
    d.text((hx, hy), header_lime, font=f_hdr, fill=LIME)
    d.line([(dx0 + 16, dy0 + 52), (dx1 - 16, dy0 + 52)], fill=BORDER, width=1)
    # rows: ALL WHITE, no '=', columns spread across the width.
    # Paid rows shift the price column left to clear the Paid pill.
    time_x = dx0 + 92 if paid else dx0 + 142
    term_ra = dx0 + 192 if paid else dx0 + 262
    price_ra = dx0 + 272 if paid else dx1 - 16
    ry = dy0 + 68
    for name, time, term, price in rows:
        d.text((dx0 + 16, ry), name, font=f_rowb, fill=WHITE)
        d.text((time_x, ry), time, font=f_row, fill=WHITE)
        d.text((term_ra, ry), term, font=f_row, fill=WHITE, anchor="ra")
        if paid:
            d.text((price_ra, ry), price, font=f_row, fill=WHITE,
                   anchor="ra")
            px0, py0, px1, py1 = dx1 - 16 - 72, ry - 8, dx1 - 16, ry + 24
            d.rounded_rectangle([px0, py0, px1, py1], radius=16, fill=LIME)
            d.text(((px0 + px1) // 2, (py0 + py1) // 2), "Paid", font=f_paid,
                   fill=DARK, anchor="mm")
        else:
            d.text((dx1 - 16, ry), price, font=f_row, fill=WHITE,
                   anchor="ra")
        ry += 36
    d.text((dx1 - 16, dy1 - 32), "Close", font=f_close, fill=LIME,
           anchor="ra")


# ---- Sales dialog (JP-FREE, his exact example) ----
sales_dialog(
    8, 20, 382, 204,
    "DEC9 - SALES 2 KEYS 6 M", "20000 KS",
    [("1. Saw-SG", "11:12 AM", "3 M", "10000ks"),
     ("2. SeinToe-SG", "11:12 AM", "3 M", "10000ks")],
)
# ---- Credit dialog (same pattern + Paid) ----
sales_dialog(
    8, 232, 382, 384,
    "DEC9 - CREDIT 1 KEY 3 M", "10000 KS",
    [("1. aaa-JP", "11:12 AM", "3 M", "10000ks")],
    paid=True,
)

img.save("/home/hatch/workspace/khp-outline-manager/v109-sales-big-sample.png")
print("saved v109-sales-big-sample.png")
