#!/usr/bin/env python3
"""v1.0.15 candidate sample — badged keys show full name + date.
User 2026-12-10 ~01:45: TG / OFF / TG+OFF badges only appear on some
keys — be careful with those; give the name as much space as possible
so the FULL name + date shows; treat them as a special case.
Two treatments:
  A (recommendation): name auto-shrinks just enough to fit on one
     line with the pills — card height stays uniform.
  B: pills move to their own line under the name — name stays full
     size at full width, but the card grows taller.
Real key from his screenshot: MoeKyaw_Exp_10_12_2026, [TG] + OFF,
0 B / 500.0 GB, Exp 10/12/2026, dimmed card, grey dot.
English only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_pill = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 12)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)

BG = (8, 13, 8)
CARD_DIM = (22, 25, 28)
LIME = (57, 255, 20)
RED = (255, 82, 82)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
GREY_DIM = (110, 118, 110)
DARK = (0, 0, 0)

W = 390
img = Image.new("RGB", (W, 520), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "Badged keys — full name + date", font=f_title, fill=WHITE)
y = 46


def pill(x_right, y0, text, bg, fg):
    tw = d.textlength(text, font=f_pill)
    w = tw + 16
    x0 = x_right - w
    d.rounded_rectangle([x0, y0, x_right, y0 + 24], radius=12, fill=bg)
    d.text((x0 + 8, y0 + 4), text, font=f_pill, fill=fg)
    return x0


def pills_width():
    # TG + OFF with an 8px gap, as drawn right-aligned.
    return (d.textlength("TG", font=f_pill) + 16) + 8 + \
        (d.textlength("OFF", font=f_pill) + 16)


def fit_name(name, avail):
    # Auto-shrink from 16px down to 12px until the full name fits.
    for size in (16, 15, 14, 13, 12):
        f = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", size)
        if d.textlength(name, font=f) <= avail:
            return f, size
    f = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 12)
    return f, 12


def bar_and_sub(y0, usage, exp, disabled=True):
    by = y0 + 52
    d.rounded_rectangle([32, by, 330, by + 6], radius=3,
                        fill=(60, 64, 60))
    d.ellipse([342, by - 5, 358, by + 11], fill=GREY)
    d.text((32, y0 + 68), usage, font=f_sub, fill=GREY_DIM)
    ew = d.textlength(exp, font=f_sub)
    d.text((358 - ew, y0 + 68), exp, font=f_sub, fill=GREY_DIM)


NAME = "MoeKyaw_Exp_10_12_2026"

# ---- Option A: auto-shrunk name, pills on the same line ----
d.text((16, y), "A: name shrinks to fit", font=f_lab, fill=LIME)
y += 26
h = 104
d.rounded_rectangle([16, y, 374, y + h], radius=16, fill=CARD_DIM)
avail = 358 - 32 - pills_width() - 8
fname, fsize = fit_name(NAME, avail)
d.text((32, y + 14), NAME, font=fname, fill=GREY_DIM)
x = pill(358, y + 12, "OFF", RED, WHITE)
pill(x - 8, y + 12, "TG", LIME, DARK)
bar_and_sub(y, "0 B / 500.0 GB", "Exp 10/12/2026")
d.text((16, y + h + 4), f"Name fits at {fsize}px — full date shows",
       font=f_lab, fill=GREY)
y += h + 30

# ---- Option B: pills on their own line, name full size ----
d.text((16, y), "B: pills on their own line", font=f_lab, fill=WHITE)
y += 26
h = 140
d.rounded_rectangle([16, y, 374, y + h], radius=16, fill=CARD_DIM)
f16 = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
d.text((32, y + 14), NAME, font=f16, fill=GREY_DIM)
x = pill(358, y + 46, "OFF", RED, WHITE)
pill(x - 8, y + 46, "TG", LIME, DARK)
by = y + 88
d.rounded_rectangle([32, by, 330, by + 6], radius=3,
                    fill=(60, 64, 60))
d.ellipse([342, by - 5, 358, by + 11], fill=GREY)
d.text((32, y + 104), "0 B / 500.0 GB", font=f_sub, fill=GREY_DIM)
ew = d.textlength("Exp 10/12/2026", font=f_sub)
d.text((358 - ew, y + 104), "Exp 10/12/2026", font=f_sub,
       fill=GREY_DIM)
y += h + 6

img = img.crop((0, 0, W, y + 8))
img.save("/home/hatch/workspace/khp-outline-manager/v1015-badged-name-sample.png")
print("saved v1015-badged-name-sample.png")
