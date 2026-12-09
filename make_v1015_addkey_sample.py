#!/usr/bin/env python3
"""v1.0.15 candidate sample — Add Key dialog, fields + checkboxes.
User 2026-12-10 ~02:22 (screenshot of Add key on JP-FREE, MoeZaw,
Custom GB 500 / price 5000 / date 12/12/2026): 'Add key card Name,
Custom GB/Price/Date are not completely invisible anymore, but not
all clear yet. Adjust a bit more. The Credit / Don't / TG etc. boxes
must be aligned. Show sample.'
Fixes: fields a touch taller with more inner padding so the text sits
fully clear with breathing room; ALL checkbox squares share one left
edge (Credit, Don't count, TG) and VIBER sits in a fixed second
column on the same row. Nothing removed; dialog still fits one
screen.
English only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_dlg = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 24)
f_sec = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 17)
f_cap = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_val = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 17)
f_pre = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 16)
f_chk = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 16)
f_btn = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)

BG = (8, 13, 8)
DLG = (44, 48, 52)
FIELD = (58, 62, 66)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
DARK = (0, 0, 0)

W = 390
img = Image.new("RGB", (W, 780), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "Add key — clear fields, aligned", font=f_title,
       fill=WHITE)
y = 46
d.text((16, y), "Fields taller, text has room; boxes line up",
       font=f_lab, fill=LIME)
y += 30

dx0, dx1 = 24, 366
dy = y
cx = dx0 + 20          # content left edge inside the dialog
cr = dx1 - 20          # content right edge
d.rounded_rectangle([dx0, dy, dx1, dy + 652], radius=20, fill=DLG)
d.text((cx, dy + 16), "Add key", font=f_dlg, fill=WHITE)
ry = dy + 64


def field(y0, label, value, x0=None, x1=None, label_col=GREY):
    x0 = cx if x0 is None else x0
    x1 = cr if x1 is None else x1
    h = 60
    d.rounded_rectangle([x0, y0, x1, y0 + h], radius=10, outline=GREY,
                        width=1, fill=FIELD)
    # Floating label sitting on the top border.
    lw = d.textlength(label, font=f_cap)
    d.rectangle([x0 + 10, y0 - 9, x0 + 10 + lw + 8, y0 + 9], fill=DLG)
    d.text((x0 + 14, y0 - 8), label, font=f_cap, fill=label_col)
    d.text((x0 + 14, y0 + 20), value, font=f_val, fill=WHITE)
    return y0 + h


ry = field(ry, "Key name *", "MoeZaw")
ry += 22
d.text((cx, ry), "Preset", font=f_sec, fill=WHITE)
ry += 28
for left, price in (("1M \u2022 400 GB", "4,000 Ks"),
                    ("2M \u2022 1000 GB", "7,000 Ks"),
                    ("3M \u2022 1500 GB", "10,000 Ks")):
    d.text((cx, ry), left, font=f_pre, fill=GREY)
    pw = d.textlength(price, font=f_pre)
    d.text((cr - pw, ry), price, font=f_pre, fill=LIME)
    ry += 28
d.text((cx, ry), "Edit presets", font=f_sec, fill=LIME)
ry += 30
d.text((cx, ry), "Custom", font=f_sec, fill=WHITE)
ry += 28
mid = (cx + cr) // 2
field(ry, "Custom GB", "500", x1=mid - 6)
field(ry, "Custom price", "5000", x0=mid + 6)
ry += 60
ry += 22
ry = field(ry, "Custom expiry date", "12/12/2026", label_col=LIME)
ry += 26


def check(y0, label, x0=None):
    x0 = cx if x0 is None else x0
    d.rectangle([x0, y0, x0 + 20, y0 + 20], outline=WHITE, width=2)
    d.text((x0 + 28, y0), label, font=f_chk, fill=WHITE)
    return y0 + 30


# All checkbox squares share the same left edge (cx).
ry = check(ry, "Credit - customer pays later")
ry = check(ry, "Don't count this key as a sale")
ry = check(ry, "TG")
check(ry - 30, "VIBER", x0=cx + 170)
ry += 18

# Cancel / Create & Copy.
cw = d.textlength("Cancel", font=f_btn)
d.text((cr - 200 - cw, ry + 8), "Cancel", font=f_btn, fill=LIME)
d.rounded_rectangle([cr - 190, ry - 4, cr, ry + 40], radius=22,
                    fill=LIME)
sw = d.textlength("Create & Copy", font=f_btn)
d.text((cr - 190 + (190 - sw) / 2, ry + 8), "Create & Copy",
       font=f_btn, fill=DARK)

y = dy + 652 + 6
img = img.crop((0, 0, W, y + 8))
img.save("/home/hatch/workspace/khp-outline-manager/v1015-addkey-sample.png")
print("saved v1015-addkey-sample.png")
