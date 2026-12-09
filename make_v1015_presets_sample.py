#!/usr/bin/env python3
"""v1.0.15 candidate sample — Key presets editor with + / - rows.
User 2026-12-10 ~02:14 (two screenshots of the Key presets dialog,
3 rows: 1M 400GB 4000 / 2M 1000GB 7000 / 3M 1500GB 10000): 'For the
Preset section, so the boxes can be increased/decreased when needed,
keep them with + - buttons, or recommend any sample.'
Design: a small red '-' circle at the left of every row removes that
row (the last remaining preset cannot be removed); a '+ Add preset'
button below the rows appends a blank row (e.g. for a 6M preset).
Removing a preset never touches keys already made with it. Cancel /
Save stay at the bottom.
English only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_dlg = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 24)
f_cap = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_val = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 17)
f_btn = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_add = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)

BG = (8, 13, 8)
DLG = (44, 48, 52)
FIELD = (58, 62, 66)
LIME = (57, 255, 20)
RED = (255, 82, 82)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
DARK = (0, 0, 0)

W = 390
img = Image.new("RGB", (W, 560), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "Key presets — + / - rows", font=f_title,
       fill=WHITE)
y = 46
d.text((16, y), "Minus removes a row, plus adds one", font=f_lab,
       fill=LIME)
y += 30

# Dialog
dx0, dx1 = 24, 366
dy = y
dh = 452
d.rounded_rectangle([dx0, dy, dx1, dy + dh], radius=20, fill=DLG)
d.text((dx0 + 20, dy + 18), "Key presets", font=f_dlg, fill=WHITE)
ry = dy + 70


def row(y0, months, gb, price):
    # Red '-' circle at the left of the row.
    d.ellipse([dx0 + 16, y0 + 22, dx0 + 40, y0 + 46], fill=RED)
    d.line([(dx0 + 22, y0 + 34), (dx0 + 34, y0 + 34)], fill=WHITE,
           width=2)
    fx = dx0 + 48
    fw = 92
    gap = 8
    for i, (cap, val) in enumerate((("Months", months), ("GB", gb),
                                    ("Price (Ks)", price))):
        x0 = fx + i * (fw + gap)
        d.rounded_rectangle([x0, y0, x0 + fw, y0 + 64], radius=10,
                            outline=GREY, width=1, fill=FIELD)
        cw = d.textlength(cap, font=f_cap)
        d.text((x0 + (fw - cw) / 2, y0 - 8), cap, font=f_cap,
               fill=GREY)
        d.text((x0 + 12, y0 + 20), val, font=f_val, fill=WHITE)
    return y0 + 84


ry = row(ry, "1", "400", "4000")
ry = row(ry, "2", "1000", "7000")
ry = row(ry, "3", "1500", "10000")

# '+ Add preset' button (lime outline).
d.rounded_rectangle([dx0 + 48, ry, dx1 - 20, ry + 44], radius=22,
                    outline=LIME, width=2)
at = "+ Add preset"
aw = d.textlength(at, font=f_add)
d.text(((dx0 + 48 + dx1 - 20 - aw) / 2, ry + 11), at, font=f_add,
       fill=LIME)
ry += 44 + 18

# Cancel / Save.
cw = d.textlength("Cancel", font=f_btn)
d.text((dx1 - 20 - 130 - cw - 16, ry + 8), "Cancel", font=f_btn,
       fill=LIME)
d.rounded_rectangle([dx1 - 20 - 130, ry - 4, dx1 - 20, ry + 40],
                    radius=22, fill=LIME)
sw = d.textlength("Save", font=f_btn)
d.text((dx1 - 20 - 130 + (130 - sw) / 2, ry + 8), "Save",
       font=f_btn, fill=DARK)

y = dy + dh + 6
img = img.crop((0, 0, W, y + 8))
img.save("/home/hatch/workspace/khp-outline-manager/v1015-presets-sample.png")
print("saved v1015-presets-sample.png")
