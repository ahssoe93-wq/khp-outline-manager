#!/usr/bin/env python3
"""v1.0.14 candidate sample — key menu shows the SAME state pill
as the card.
User 2026-12-09 ~20:07 (replying to the disabled sample): he likes
it, but wants the OFF / ON in the key popup menu to be consistent
with the sample pill. Design: the Disable/Enable menu row carries
the same pill as the card — green ON pill when the key is enabled,
grey Disabled pill when it is disabled (Option A style, the
recommended one). Tapping the row flips the state.
English only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_row = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_name = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 14)
f_pill = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 11)

BG = (8, 13, 8)
DIALOG = (38, 42, 48)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
RED = (255, 90, 90)
DARK = (0, 0, 0)
PILL_GREY_BG = (74, 80, 74)
PILL_GREY_TX = (215, 220, 215)

W = 390
img = Image.new("RGB", (W, 640), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "Menu pill matches the card pill", font=f_title, fill=WHITE)
y = 48


def pill(x_right, y0, text, bg, fg):
    w = d.textlength(text, font=f_pill) + 18
    x0 = x_right - w
    d.rounded_rectangle([x0, y0, x_right, y0 + 22], radius=11, fill=bg)
    d.text((x0 + w / 2, y0 + 11), text, font=f_pill, fill=fg, anchor="mm")


def menu(y0, key_name, enabled):
    rows = ["Copy Key", "QR Code", "Edit Key", "Change Server"]
    h = 52 + len(rows) * 40 + 48 + 16
    d.rounded_rectangle([40, y0, 350, y0 + h], radius=18, fill=DIALOG)
    d.text((60, y0 + 14), key_name, font=f_name, fill=GREY)
    yy = y0 + 52
    for r in rows:
        d.text((60, yy), r, font=f_row, fill=WHITE)
        yy += 40
    # Disable / Enable row with the state pill (same as the card)
    label = "Disable key" if enabled else "Enable key"
    d.text((60, yy), label, font=f_row, fill=WHITE)
    if enabled:
        pill(330, yy - 2, "ON", LIME, DARK)
    else:
        pill(330, yy - 2, "Disabled", PILL_GREY_BG, PILL_GREY_TX)
    yy += 40
    d.text((60, yy), "Delete", font=f_row, fill=RED)
    return y0 + h


d.text((16, y), "Key is ON — menu shows green ON pill", font=f_lab,
       fill=LIME)
y += 26
y = menu(y, "Goe_Exp_9_2_2027", enabled=True) + 22

d.text((16, y), "Key is OFF — menu shows grey Disabled pill", font=f_lab,
       fill=WHITE)
y += 26
y = menu(y, "HeinThuAung", enabled=False) + 22

img = img.crop((0, 0, W, y))
img.save("/home/hatch/workspace/khp-outline-manager/v1014-menu-pill-sample.png")
print("saved v1014-menu-pill-sample.png")
