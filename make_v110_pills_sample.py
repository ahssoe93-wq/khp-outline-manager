#!/usr/bin/env python3
"""v1.0.11 candidate sample — GREEN state on a card.
User 2026-12-09 ~13:01: 'Where Green state' — he wants to see the green
dot on an actual key card, not just in the legend.
No real key has usage yet (all 0 B), so AungLin's card is shown
ILLUSTRATIVELY green with example usage '856.0 MB / 1500.0 GB' — what
the card looks like after the customer starts using the key. AungThin's
card stays GREY with its real '0 B / 1500.0 GB' (never used yet).
Dot is 16px (bigger, per his 12:58 order). Pills in fixed slots,
GB as 'Usage / GB limit'.
390px wide, dark + neon green. PNG only — no app code touched.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_name = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_pill = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)

BG = (8, 13, 8)
CARD = (30, 42, 30)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
DOT_GREY = (150, 160, 150)
BORDER = (60, 70, 60)
DARK = (0, 0, 0)
CREDIT_BG = (101, 67, 33)
CREDIT_TX = (255, 176, 0)
BAR_BG = (50, 60, 50)

W, H = 390, 276
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)

# Fixed pill slots (right-aligned group): slot 1 right edge 288,
# slot 2 right edge 358. Same on every card -> vertical alignment.
SLOT1_RA = 288
SLOT2_RA = 358


def pill(x1, y0, y1, text, fill, fg):
    w = d.textlength(text, font=f_pill) + 20
    x0 = x1 - w
    d.rounded_rectangle([x0, y0, x1, y1], radius=8, fill=fill)
    d.text(((x0 + x1) // 2, (y0 + y1) // 2), text, font=f_pill, fill=fg,
           anchor="mm")
    return x0


def key_card(y0, name, first_pill, dot_color, usage):
    y1 = y0 + 110
    d.rounded_rectangle([16, y0, 374, y1], radius=16, fill=CARD,
                        outline=BORDER, width=1)
    d.text((32, y0 + 14), name, font=f_name, fill=WHITE)
    # slot 2 (Credit) first, then slot 1 (TG/VB) — both fixed
    pill(SLOT2_RA, y0 + 12, y0 + 40, "Credit", CREDIT_BG, CREDIT_TX)
    pill(SLOT1_RA, y0 + 12, y0 + 40, first_pill, LIME, DARK)
    # usage bar + BIG status dot (16px): green = recently used,
    # grey = not used.
    d.line([(32, y0 + 58), (350, y0 + 58)], fill=BAR_BG, width=3)
    d.ellipse([350, y0 + 50, 366, y0 + 66], fill=dot_color)
    d.text((32, y0 + 72), usage, font=f_sub, fill=GREY)
    d.text((358, y0 + 72), "Exp 09/03/2027", font=f_sub, fill=GREY,
           anchor="ra")


# Green state (ILLUSTRATIVE — what it looks like after the customer
# uses the key). Grey state (REAL — AungThin, 0 B, never used yet).
key_card(20, "AungLin_Exp_9_3_2027", "VB", LIME, "856.0 MB / 1500.0 GB")
key_card(146, "AungThin_Exp_9_3_2027", "TG", DOT_GREY, "0 B / 1500.0 GB")

img.save("/home/hatch/workspace/khp-outline-manager/v110-pills-sample.png")
print("saved v110-pills-sample.png")
