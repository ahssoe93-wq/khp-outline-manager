#!/usr/bin/env python3
"""v1.0.12 candidate sample — On/Off INSIDE the key popup menu.
User 2026-12-09 ~17:29: 'I'm indecisive — thinking whether putting
Off/On in the popup that appears when you press a key would be
better.'
Design: long-press (tap) a key -> the usual menu (Copy Key / QR Code
/ Edit Key / Change Server / Delete) with one new row, 'Disable key'
(white like the others; reads 'Enable key' when the key is already
disabled). Tap it -> key flips on/off, menu closes. The card itself
stays EXACTLY as today: no switch on the card, no 'Exp' change, and
a disabled key still shows dimmed. AungLin's menu shown (enabled, so
the row reads 'Disable key').
Background: dimmed SG-FREE list (real keys). 390px wide, dark +
neon green. PNG only — no app code touched.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 22)
f_name = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_pill = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_sort = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_menu = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_menu_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)

BG = (8, 13, 8)
CARD = (30, 42, 30)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
BORDER = (60, 70, 60)
DARK = (0, 0, 0)
CREDIT_BG = (101, 67, 33)
CREDIT_TX = (255, 176, 0)
BAR_BG = (50, 60, 50)
SEARCH_BG = (38, 50, 38)
RED = (235, 90, 90)
DIALOG_BG = (38, 50, 38)

W = 390
H = 760
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)

# --- dimmed background: SG-FREE list (real keys) ---
d.text((16, 14), "SG-FREE", font=f_title, fill=WHITE)
d.text((16, 46), "● Online • 19 keys", font=f_sub, fill=LIME)
d.text((374, 22), "⋮", font=f_title, fill=GREY, anchor="ra")
y = 78
d.rounded_rectangle([16, y, 374, y + 44], radius=12, fill=SEARCH_BG)
d.text((30, y + 12), "Search keys or paste a key link...", font=f_sub,
       fill=GREY)
y += 56
d.text((16, y + 6), "Sort:", font=f_sort, fill=GREY)
sx = 62
for label, sel in [("Newest", True), ("Expiry", False), ("Usage", False),
                   ("Credit", False)]:
    w = d.textlength(label, font=f_sort) + 22
    if sel:
        d.rounded_rectangle([sx, y, sx + w, y + 30], radius=8, fill=LIME)
        d.text((sx + w / 2, y + 15), label, font=f_sort, fill=DARK,
               anchor="mm")
    else:
        d.rounded_rectangle([sx, y, sx + w, y + 30], radius=8, fill=CARD,
                            outline=BORDER, width=1)
        d.text((sx + w / 2, y + 15), label, font=f_sort, fill=GREY,
               anchor="mm")
    sx += w + 8
y += 42
d.text((16, y), "• Sales : 1 Key = 7,000 ks  • Credit : 2 keys = 20,000 ks",
       font=f_sub, fill=GREY)
y += 30


def pill(x1, y0, y1, text, fill, fg):
    w = d.textlength(text, font=f_pill) + 20
    x0 = x1 - w
    d.rounded_rectangle([x0, y0, x1, y1], radius=8, fill=fill)
    d.text(((x0 + x1) // 2, (y0 + y1) // 2), text, font=f_pill, fill=fg,
           anchor="mm")


def key_card(y0, name, first_pill, credit, usage, exp):
    y1 = y0 + 96
    d.rounded_rectangle([16, y0, 374, y1], radius=16, fill=CARD,
                        outline=BORDER, width=1)
    cx, cy = 32, y0 + 26
    d.ellipse([cx - 8, cy - 8, cx + 8, cy + 8], outline=GREY, width=2)
    d.text((50, y0 + 12), name, font=f_name, fill=WHITE)
    if credit:
        pill(358, y0 + 12, y0 + 40, "Credit", CREDIT_BG, CREDIT_TX)
    if first_pill:
        pill(288, y0 + 12, y0 + 40, first_pill, LIME, DARK)
    d.line([(50, y0 + 56), (336, y0 + 56)], fill=BAR_BG, width=3)
    d.ellipse([336, y0 + 51, 346, y0 + 61], fill=GREY)
    d.text((50, y0 + 68), usage, font=f_sub, fill=GREY)
    d.text((358, y0 + 68), exp, font=f_sub, fill=GREY, anchor="ra")


key_card(y, "AungLin_Exp_9_3_2027", "VB", True, "0 B / 1500.0 GB",
         "Exp 09/03/2027")
y += 106
key_card(y, "AungThin_Exp_9_3_2027", "TG", True, "0 B / 1500.0 GB",
         "Exp 09/03/2027")
y += 106
key_card(y, "AungZin_Exp_9_2_2027", None, False, "0 B / 1000.0 GB",
         "Exp 09/02/2027")

# --- dim overlay ---
overlay = Image.new("RGBA", (W, H), (0, 0, 0, 150))
img = Image.alpha_composite(img.convert("RGBA"), overlay)
d = ImageDraw.Draw(img)

# --- key popup menu dialog (AungLin, enabled) ---
dx0, dx1 = 35, 355
rows = [
    ("Copy Key", WHITE),
    ("QR Code", WHITE),
    ("Edit Key", WHITE),
    ("Change Server", WHITE),
    ("Disable key", WHITE),
    ("Delete", RED),
]
title_h, row_h = 52, 46
dy0 = (H - (title_h + row_h * len(rows) + 16)) // 2
dy1 = dy0 + title_h + row_h * len(rows) + 16
d.rounded_rectangle([dx0, dy0, dx1, dy1], radius=16, fill=DIALOG_BG,
                    outline=BORDER, width=1)
d.text((dx0 + 24, dy0 + 16), "AungLin_Exp_9_3_2027", font=f_menu_title,
       fill=WHITE)
d.line([(dx0 + 16, dy0 + title_h), (dx1 - 16, dy0 + title_h)],
       fill=BORDER, width=1)
ry = dy0 + title_h + 8
for label, col in rows:
    d.text((dx0 + 24, ry + 12), label, font=f_menu, fill=col)
    ry += row_h

img.convert("RGB").save(
    "/home/hatch/workspace/khp-outline-manager/v1012-menu-toggle-sample.png")
print("saved v1012-menu-toggle-sample.png")
