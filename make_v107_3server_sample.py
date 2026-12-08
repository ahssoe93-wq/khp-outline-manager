#!/usr/bin/env python3
"""Sample for KHP Outline Manager v1.0.7: create one key on SG+JP+TH at once
(user 2026-12-09 ~02:13 liked the idea, asked for detail; 2026-12-09 ~03:06
asked to 'Show sample' — design approval only, NOT a build order).

Flow: one Add key form, tick the servers, enter ONE base name (KHP-VPN2),
same GB + expiry for all. The app auto-adds -SG / -JP / -TH to the name
per server. One Create & Copy produces three keys and three links.
Sample (390px wide, dark + neon green, real values):
v107-3server-sample.png — name KHP-VPN2, SG + JP + TH all ticked,
1M preset selected, preview of the 3 keys that will be created.
PNG only — no app code touched.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_dlg = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 18)
f_key = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_meta = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 12)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_row = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_rowb = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 14)
f_field = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_flab = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 12)
f_btn = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)

BG = (8, 13, 8)
DLG = (30, 42, 30)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
MUTED = (110, 120, 110)
DARKTXT = (0, 0, 0)
BORDER = (60, 70, 60)

W, H = 390, 780
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)

# dimmed key list behind the dialog
for yy in [26, 33, 40]:
    d.line([(16, yy), (34, yy)], fill=(70, 78, 70), width=2)
d.text((46, 22), "SG-FREE", font=f_title, fill=(90, 98, 90))
d.ellipse([46, 56, 56, 66], fill=(70, 90, 70))
d.text((62, 54), "Online \u2022 5 keys", font=f_sub, fill=(90, 98, 90))
y = 92
for _ in range(2):
    d.rounded_rectangle([14, y, 376, y + 86], radius=12, fill=(14, 19, 14))
    y += 98

# dialog — starts below the SG-FREE header so the title never overlaps it
x0, x1 = 20, 370
x, w = 40, 310
y0 = 100
y = y0
d.text((x, y + 14), "Add key", font=f_dlg, fill=WHITE)
y += 52

# Key name (base name) field
d.rounded_rectangle([x, y, x + w, y + 54], radius=10, outline=BORDER, width=1)
lab = "Key name"
tw = d.textlength(lab, font=f_flab)
d.rectangle([x + 10, y - 8, x + 16 + tw, y + 8], fill=DLG)
d.text((x + 13, y - 8), lab, font=f_flab, fill=GREY)
d.text((x + 14, y + 27), "KHP-VPN2", font=f_field, fill=WHITE, anchor="lm")
y += 70

# Servers — three equal boxes, all ticked
d.text((x, y), "Servers", font=f_lab, fill=WHITE)
y += 26
gap = 10
bw = (w - 2 * gap) // 3
bh = 48
for i, label in enumerate(["SG", "JP", "TH"]):
    bx = x + i * (bw + gap)
    d.rounded_rectangle([bx, y, bx + bw, y + bh], radius=10, outline=LIME,
                        width=1)
    # lime tick box
    d.rounded_rectangle([bx + 12, y + 15, bx + 30, y + 33], radius=4,
                        fill=LIME)
    d.text((bx + 21, y + 24), "\u2713", font=f_rowb, fill=DARKTXT,
           anchor="mm")
    d.text((bx + 38, y + 24), label, font=f_rowb, fill=WHITE, anchor="lm")
y += bh + 6
d.text((x, y), "auto adds -SG / -JP / -TH to the name", font=f_meta,
       fill=MUTED)
y += 24

# Preset
d.text((x, y), "Preset", font=f_lab, fill=WHITE)
y += 26
presets = [("1M \u2022 400 GB", "4,000 Ks"),
           ("2M \u2022 1000 GB", "7,000 Ks"),
           ("3M \u2022 1500 GB", "10,000 Ks")]
for i, (left, right) in enumerate(presets):
    h = 46
    if i == 0:
        d.rounded_rectangle([x, y, x + w, y + h], radius=10, fill=LIME)
        d.text((x + 14, y + h / 2), left, font=f_rowb, fill=DARKTXT,
               anchor="lm")
        d.text((x + w - 14, y + h / 2), right, font=f_rowb, fill=DARKTXT,
               anchor="rm")
    else:
        d.text((x + 14, y + h / 2), left, font=f_row, fill=WHITE,
               anchor="lm")
        d.text((x + w - 14, y + h / 2), right, font=f_rowb, fill=LIME,
               anchor="rm")
    y += h + 4
y += 4

# Preview — the 3 keys that will be created
d.text((x, y), "Will create 3 keys", font=f_lab, fill=WHITE)
y += 26
for name in ["KHP-VPN2-SG", "KHP-VPN2-JP", "KHP-VPN2-TH"]:
    d.text((x, y), "\u2022  " + name + "  \u2022  400 GB  \u2022  Exp 9/1/2027",
           font=f_row, fill=GREY)
    y += 24
y += 8

# Buttons: Cancel + Create & Copy
label = "Create & Copy"
bw2 = int(d.textlength(label, font=f_btn)) + 36
bx1 = x + w
bx0 = bx1 - bw2
d.rounded_rectangle([bx0, y, bx1, y + 48], radius=24, fill=LIME)
d.text(((bx0 + bx1) / 2, y + 24), label, font=f_btn, fill=DARKTXT,
       anchor="mm")
d.text((bx0 - 24, y + 24), "Cancel", font=f_btn, fill=LIME, anchor="rm")
y += 48 + 20

d.rounded_rectangle([x0, y0, x1, y], radius=16, outline=BORDER, width=1)
img.save("/home/hatch/workspace/khp-outline-manager/v107-3server-sample.png")
print("saved v107-3server-sample.png, dialog bottom", y)
