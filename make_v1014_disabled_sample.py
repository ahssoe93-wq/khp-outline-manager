#!/usr/bin/env python3
"""v1.0.14 candidate sample — DISABLED key distinction.
User 2026-12-09 ~20:02: he disabled HeinThuAung, but the disabled
key looks the same as other keys — can't tell it is off. He asked
for Muse's suggestion on how to make it distinct.
v1.0.13's dimming alone proved too subtle.
Option A (Muse recommends): grey "Disabled" pill in the pill row
(same right-aligned pill group as TG/VB/Credit) + dimmed card.
Option B: red "OFF" pill + dimmed card — louder, but red already
means Delete/error in this app, so it can read as a problem.
Real data: JP-FREE from his screenshots (29 keys); HeinThuAung's
usage/expiry in the sample are illustrative — only the distinction
is the point. 390px wide, dark + neon green. PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_opt = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_name = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_pill = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 11)

BG = (8, 13, 8)
CARD = (30, 42, 30)
CARD_DIM = (20, 28, 20)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
DIMTEXT = (120, 128, 120)
BORDER = (60, 70, 60)
BORDER_DIM = (45, 52, 45)
BAR_BG = (50, 60, 50)
PILL_GREY_BG = (74, 80, 74)
PILL_GREY_TX = (215, 220, 215)
PILL_RED_BG = (198, 40, 40)

W = 390
img = Image.new("RGB", (W, 700), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "How to tell a Disabled key apart", font=f_title, fill=WHITE)
y = 52

CARD_H = 96
GAP = 10


def pill(x_right, y0, text, bg, fg):
    w = d.textlength(text, font=f_pill) + 18
    x0 = x_right - w
    d.rounded_rectangle([x0, y0, x_right, y0 + 22], radius=11, fill=bg)
    d.text((x0 + w / 2, y0 + 11), text, font=f_pill, fill=fg, anchor="mm")
    return x0


def key_card(y0, name, usage, exp, disabled=False, pill_style=None):
    y1 = y0 + CARD_H
    fill = CARD_DIM if disabled else CARD
    border = BORDER_DIM if disabled else BORDER
    d.rounded_rectangle([16, y0, 374, y1], radius=16, fill=fill,
                        outline=border, width=1)
    name_col = DIMTEXT if disabled else WHITE
    # Name — shorten if a pill sits on the same row.
    if pill_style:
        name_w = d.textlength(name, font=f_name)
        while name_w > 200 and len(name) > 4:
            name = name[:-1]
            name_w = d.textlength(name, font=f_name)
        if len(name) < len("HeinThuAung"):
            name = name + "…"
    d.text((50, y0 + 12), name, font=f_name, fill=name_col)
    if pill_style == "grey":
        pill(358, y0 + 12, "Disabled", PILL_GREY_BG, PILL_GREY_TX)
    elif pill_style == "red":
        pill(358, y0 + 12, "OFF", PILL_RED_BG, WHITE)
    # usage bar + dot (grey for disabled, as built)
    d.line([(50, y0 + 56), (336, y0 + 56)], fill=BAR_BG, width=3)
    d.ellipse([336, y0 + 51, 346, y0 + 61], fill=GREY)
    d.text((50, y0 + 68), usage, font=f_sub, fill=DIMTEXT if disabled else GREY)
    d.text((358, y0 + 68), exp, font=f_sub,
           fill=DIMTEXT if disabled else GREY, anchor="ra")


# ---- Option A ----
d.text((16, y), "Option A — Disabled pill", font=f_opt, fill=LIME)
d.text((374, y), "my pick", font=f_opt, fill=LIME, anchor="ra")
y += 28
key_card(y, "Goe_Exp_9_2_2027", "1.5 MB / 1000.0 GB", "Exp 09/02/2027")
y += CARD_H + GAP
key_card(y, "HeinThuAung", "0 B / 400.0 GB", "Exp 09/02/2027",
         disabled=True, pill_style="grey")
y += CARD_H + GAP + 14

# ---- Option B ----
d.text((16, y), "Option B — OFF pill + dimmed", font=f_opt, fill=WHITE)
y += 28
key_card(y, "Goe_Exp_9_2_2027", "1.5 MB / 1000.0 GB", "Exp 09/02/2027")
y += CARD_H + GAP
key_card(y, "HeinThuAung", "0 B / 400.0 GB", "Exp 09/02/2027",
         disabled=True, pill_style="red")
y += CARD_H + GAP

img = img.crop((0, 0, W, y))
img.save("/home/hatch/workspace/khp-outline-manager/v1014-disabled-sample.png")
print("saved v1014-disabled-sample.png")
