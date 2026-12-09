#!/usr/bin/env python3
"""v1.0.15 candidate sample — Disabled pill becomes red OFF.
User 2026-12-10 ~01:43 (screenshot of his SG-FREE list on v1.0.14,
MoeKyaw card circled): 'Show this as OFF — you even showed a sample
before — with a little red — show the sample again.'
So the card pill changes from grey 'Disabled' to RED 'OFF' (this is
the old Option B from v1014-disabled-sample.png, now explicitly
chosen). The menu ON/OFF switch stays as built in v1.0.14.
Real card from his screenshot: MoeKyaw_Exp_... [TG], 0 B / 500.0 GB,
Exp 10/12/2026, dimmed card, grey dot. Goe below is a normal key.
English only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_name = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_pill = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 12)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)

BG = (8, 13, 8)
CARD = (30, 34, 38)
CARD_DIM = (22, 25, 28)
LIME = (57, 255, 20)
RED = (255, 82, 82)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
GREY_DIM = (110, 118, 110)
DARK = (0, 0, 0)

W = 390
img = Image.new("RGB", (W, 400), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "Disabled pill — OFF in red", font=f_title, fill=WHITE)
y = 46
d.text((16, y), "Grey 'Disabled' becomes red 'OFF'", font=f_lab, fill=LIME)
y += 28


def pill(x_right, y0, text, bg, fg):
    tw = d.textlength(text, font=f_pill)
    w = tw + 16
    x0 = x_right - w
    d.rounded_rectangle([x0, y0, x_right, y0 + 24], radius=12, fill=bg)
    d.text((x0 + 8, y0 + 4), text, font=f_pill, fill=fg)
    return x0


def card(y0, name, usage, exp, disabled, tg=False):
    h = 104
    bg = CARD_DIM if disabled else CARD
    d.rounded_rectangle([16, y0, 374, y0 + h], radius=16, fill=bg)
    name_col = GREY_DIM if disabled else WHITE
    # name (truncated like his screenshot)
    d.text((32, y0 + 14), name, font=f_name, fill=name_col)
    x = 358
    if disabled:
        x = pill(x, y0 + 12, "OFF", RED, WHITE)
    if tg:
        x = pill(x - 8, y0 + 12, "TG", LIME, DARK)
    # usage bar
    by = y0 + 52
    d.rounded_rectangle([32, by, 330, by + 6], radius=3,
                        fill=(60, 64, 60))
    if not disabled:
        d.rounded_rectangle([32, by, 60, by + 6], radius=3, fill=LIME)
    # status dot at right end of the bar
    dot_col = GREY if disabled else LIME
    d.ellipse([342, by - 5, 358, by + 11], fill=dot_col)
    sub_col = GREY_DIM if disabled else GREY
    d.text((32, y0 + 68), usage, font=f_sub, fill=sub_col)
    ew = d.textlength(exp, font=f_sub)
    d.text((358 - ew, y0 + 68), exp, font=f_sub, fill=sub_col)
    return y0 + h + 12


y = card(y, "MoeKyaw_Exp_...", "0 B / 500.0 GB", "Exp 10/12/2026",
         disabled=True, tg=True)
y = card(y, "Goe_Exp_9_2_2027", "1.2 MB / 1000.0 GB", "Exp 09/02/2027",
         disabled=False)

img = img.crop((0, 0, W, y + 6))
img.save("/home/hatch/workspace/khp-outline-manager/v1015-off-pill-sample.png")
print("saved v1015-off-pill-sample.png")
