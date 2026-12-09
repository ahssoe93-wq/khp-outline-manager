#!/usr/bin/env python3
"""v1.0.14 candidate sample — ON/OFF switch in the key popup menu.
User 2026-12-09 ~22:34, clarifying 'change back': 'No no — put an
ON/OFF switch instead of Enable / Disable.' So the popup menu's
'Disable key' / 'Enable key' TEXT row is replaced by a switch row:
a Material-style switch, lime + ON when enabled, grey + OFF when
disabled. Tapping the switch flips the key. The CARD keeps the grey
'Disabled' pill + dimmed look (Option A, which he liked).
English only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_row = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_name = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 14)
f_sw = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)

BG = (8, 13, 8)
DIALOG = (38, 42, 48)
LIME = (57, 255, 20)
LIME_DIM = (46, 140, 40)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
RED = (255, 90, 90)
DARK = (0, 0, 0)
TRACK_OFF = (90, 95, 90)

W = 390
img = Image.new("RGB", (W, 720), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "ON / OFF switch in the menu", font=f_title, fill=WHITE)
y = 48


def switch(x_right, y0, on):
    # Material-style switch: 52x30 track, 24 knob.
    w, h = 52, 30
    x0 = x_right - w
    yc = y0 + h // 2
    if on:
        d.rounded_rectangle([x0, y0, x_right, y0 + h], radius=15,
                            fill=LIME)
        d.ellipse([x_right - 27, y0 + 3, x_right - 3, y0 + 27],
                  fill=WHITE)
    else:
        d.rounded_rectangle([x0, y0, x_right, y0 + h], radius=15,
                            fill=TRACK_OFF)
        d.ellipse([x0 + 3, y0 + 3, x0 + 27, y0 + 27], fill=(200, 205, 200))


def menu(y0, key_name, on):
    rows = ["Copy Key", "QR Code", "Edit Key", "Change Server"]
    h = 52 + len(rows) * 40 + 48 + 16
    d.rounded_rectangle([40, y0, 350, y0 + h], radius=18, fill=DIALOG)
    d.text((60, y0 + 14), key_name, font=f_name, fill=GREY)
    yy = y0 + 52
    for r in rows:
        d.text((60, yy), r, font=f_row, fill=WHITE)
        yy += 40
    # ON/OFF switch row (replaces the Disable/Enable text row)
    state = "ON" if on else "OFF"
    d.text((60, yy + 4), state, font=f_sw, fill=LIME if on else GREY)
    switch(330, yy - 2, on)
    yy += 40
    d.text((60, yy), "Delete", font=f_row, fill=RED)
    return y0 + h


d.text((16, y), "Key is ON — lime switch", font=f_lab, fill=LIME)
y += 26
y = menu(y, "Goe_Exp_9_2_2027", on=True) + 22

d.text((16, y), "Key is OFF — grey switch", font=f_lab, fill=WHITE)
y += 26
y = menu(y, "HeinThuAung", on=False) + 22

img = img.crop((0, 0, W, y))
img.save("/home/hatch/workspace/khp-outline-manager/v1014-menu-switch-sample.png")
print("saved v1014-menu-switch-sample.png")
