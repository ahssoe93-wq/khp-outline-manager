#!/usr/bin/env python3
"""Aligned Sales + Credit dialog sample for v1.0.9 (user 2026-12-09 ~06:24).
His complaint: the lists are uneven / misaligned — Sales row wraps the
time ('06:24' / 'AM' on two lines) and truncates the name ('FOK-...'),
Credit rows don't line up either.
Fix shown here: dialog nearly full screen (8px margins), slightly
smaller row font (12px), FIXED columns — name left, time one line,
term right-aligned, '=' fixed, amount right-aligned, 'ks' fixed,
Paid pill right. Real values from his 06:24/06:25 screenshots:
Sales: FOK-SG_Exp_9_3_2027, 06:24 AM, 3M, 10000 ks (SG-FREE, 1 sale).
Credit: aaa-JP ( 3M ) = 10000 ks + Paid (JP-FREE, 1 credit).
390px wide, dark + neon green. PNG only — no app code touched.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 18)
f_hdr = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 17)
f_tot = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_totb = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_row = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 12)
f_rowb = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 12)
f_paid = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_close = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 14)
f_h16 = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 16)
f_h16b = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)

BG = (8, 13, 8)
DLG = (30, 42, 30)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
BORDER = (60, 70, 60)
DARK = (0, 0, 0)

W, H = 390, 380
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)

# ---- Sales dialog (nearly full screen: 8px margins) ----
dx0, dy0, dx1 = 8, 20, 382
dy1 = dy0 + 150
d.rounded_rectangle([dx0 + 4, dy0 + 4, dx1 + 4, dy1 + 4], radius=16, fill=DARK)
d.rounded_rectangle([dx0, dy0, dx1, dy1], radius=16, fill=DLG,
                    outline=BORDER, width=1)
# header: ONE line, UNIFORM size for every part (neat baseline),
# separators between parts — 'Sales • 1 key • 3 M • 10000 ks'
hx = dx0 + 16
hy = dy0 + 14
d.text((hx, hy), "Sales", font=f_h16b, fill=WHITE)
hx += d.textlength("Sales", font=f_h16b) + 12
d.text((hx, hy), "1 key", font=f_h16, fill=GREY)
hx += d.textlength("1 key", font=f_h16) + 8
d.text((hx, hy), "•", font=f_h16, fill=GREY)
hx += d.textlength("•", font=f_h16) + 8
d.text((hx, hy), "3 M", font=f_h16, fill=WHITE)
hx += d.textlength("3 M", font=f_h16) + 8
d.text((hx, hy), "•", font=f_h16, fill=GREY)
hx += d.textlength("•", font=f_h16) + 8
d.text((hx, hy), "10000 ks", font=f_h16b, fill=LIME)
d.line([(dx0 + 16, dy0 + 46), (dx1 - 16, dy0 + 46)], fill=BORDER, width=1)
# row: full name (no truncation), time on ONE line, aligned columns
ry = dy0 + 62
d.text((dx0 + 16, ry), "1. FOK-SG", font=f_rowb, fill=WHITE)
d.text((dx0 + 186, ry), "06:24 AM", font=f_row, fill=GREY)
d.text((dx0 + 254, ry), "3M", font=f_row, fill=WHITE, anchor="ra")
d.text((dx0 + 262, ry), "=", font=f_row, fill=GREY)
d.text((dx0 + 314, ry), "10000", font=f_row, fill=WHITE, anchor="ra")
d.text((dx0 + 320, ry), "ks", font=f_row, fill=WHITE)
d.text((dx1 - 16, dy1 - 32), "Close", font=f_close, fill=LIME, anchor="ra")

# ---- Credit dialog (same width, same grid) ----
cx0, cy0, cx1 = 8, 200, 382
cy1 = cy0 + 150
d.rounded_rectangle([cx0 + 4, cy0 + 4, cx1 + 4, cy1 + 4], radius=16, fill=DARK)
d.rounded_rectangle([cx0, cy0, cx1, cy1], radius=16, fill=DLG,
                    outline=BORDER, width=1)
d.text((cx0 + 16, cy0 + 14), "Credit", font=f_h16b, fill=WHITE)
chx = cx0 + 16 + d.textlength("Credit", font=f_h16b) + 12
d.text((chx, cy0 + 14), "1 key", font=f_h16, fill=GREY)
chx += d.textlength("1 key", font=f_h16) + 8
d.text((chx, cy0 + 14), "•", font=f_h16, fill=GREY)
chx += d.textlength("•", font=f_h16) + 8
d.text((chx, cy0 + 14), "3 M", font=f_h16, fill=WHITE)
chx += d.textlength("3 M", font=f_h16) + 8
d.text((chx, cy0 + 14), "•", font=f_h16, fill=GREY)
chx += d.textlength("•", font=f_h16) + 8
d.text((chx, cy0 + 14), "10000 ks", font=f_h16b, fill=LIME)
d.line([(cx0 + 16, cy0 + 46), (cx1 - 16, cy0 + 46)], fill=BORDER, width=1)
ry = cy0 + 62
d.text((cx0 + 16, ry), "1. aaa-JP", font=f_rowb, fill=WHITE)
d.text((cx0 + 100, ry), "06:24 AM", font=f_row, fill=GREY)
d.text((cx0 + 196, ry), "3M", font=f_row, fill=WHITE, anchor="ra")
d.text((cx0 + 204, ry), "=", font=f_row, fill=GREY)
d.text((cx0 + 258, ry), "10000", font=f_row, fill=WHITE, anchor="ra")
d.text((cx0 + 264, ry), "ks", font=f_row, fill=WHITE)
# Paid pill, right-aligned
px0, py0, px1, py1 = cx1 - 16 - 72, ry - 8, cx1 - 16, ry + 24
d.rounded_rectangle([px0, py0, px1, py1], radius=16, fill=LIME)
d.text(((px0 + px1) // 2, (py0 + py1) // 2), "Paid", font=f_paid,
       fill=DARK, anchor="mm")
d.text((cx1 - 16, cy1 - 32), "Close", font=f_close, fill=LIME, anchor="ra")

img.save("/home/hatch/workspace/khp-outline-manager/v109-dialogs-sample.png")
print("saved v109-dialogs-sample.png")
