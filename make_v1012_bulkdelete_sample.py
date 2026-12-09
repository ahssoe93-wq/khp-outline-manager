#!/usr/bin/env python3
"""v1.0.12 candidate sample — BULK SELECT + DELETE keys.
User 2026-12-09 ~15:29: 'select the keys I want together and delete
them' — show a sample.
Real data from his JP-FREE screenshot (3:28 PM): 5 keys, Sales 1 Key =
7,000 ks, Credit 1 Key = 10,000 ks. Selection mode entered from the
top ⋮ menu -> Select. Checkbox at the left of each card; SAW-SG and
BoZaw checked (2 selected); selected cards get a lime border. Bottom
bar: '2 selected' + Cancel + red Delete. Tap Delete -> confirm dialog
('Delete 2 keys?') -> deletes together. FAB hidden in selection mode.
390px wide, dark + neon green. PNG only — no app code touched.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 22)
f_name = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_pill = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_sort = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_bar = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_check = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 11)

BG = (8, 13, 8)
CARD = (30, 42, 30)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
DIM = (110, 120, 110)
BORDER = (60, 70, 60)
DARK = (0, 0, 0)
CREDIT_BG = (101, 67, 33)
CREDIT_TX = (255, 176, 0)
BAR_BG = (50, 60, 50)
RED = (205, 60, 60)
SEARCH_BG = (38, 50, 38)

W = 390
y = 0
img = Image.new("RGB", (W, 860), BG)
d = ImageDraw.Draw(img)

# Header: JP-FREE + Online • 5 keys (kept as in his screenshot)
d.text((16, 14), "JP-FREE", font=f_title, fill=WHITE)
d.text((16, 46), "● Online • 5 keys", font=f_sub, fill=LIME)
d.text((374, 22), "⋮", font=f_title, fill=GREY, anchor="ra")
y = 78

# Search box (kept)
d.rounded_rectangle([16, y, 374, y + 44], radius=12, fill=SEARCH_BG)
d.text((30, y + 12), "Search keys or paste a key link...", font=f_sub,
       fill=GREY)
y += 56

# Sort row (kept): Newest selected green, others dark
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

# Summary line (kept, real numbers)
d.text((16, y), "• Sales : 1 Key = 7,000 ks  • Credit : 1 Key = 10,000 ks",
       font=f_sub, fill=GREY)
y += 30

CARD_H = 96
GAP = 10


def key_card(y0, name, credit, usage, exp, checked):
    y1 = y0 + CARD_H
    border = LIME if checked else BORDER
    bw = 2 if checked else 1
    d.rounded_rectangle([16, y0, 374, y1], radius=16, fill=CARD,
                        outline=border, width=bw)
    # checkbox at the left (selection mode only) — SMALL circle,
    # user 2026-12-09 ~15:41: keep it tiny.
    cx, cy = 32, y0 + 26
    if checked:
        d.ellipse([cx - 8, cy - 8, cx + 8, cy + 8], fill=LIME)
        d.text((cx, cy), "✓", font=f_check, fill=DARK, anchor="mm")
    else:
        d.ellipse([cx - 8, cy - 8, cx + 8, cy + 8],
                  outline=GREY, width=2)
    # name shifted right for the checkbox; Credit pill fixed top-right
    d.text((50, y0 + 12), name, font=f_name, fill=WHITE)
    if credit:
        w = d.textlength("Credit", font=f_pill) + 20
        d.rounded_rectangle([358 - w, y0 + 12, 358, y0 + 40], radius=8,
                            fill=CREDIT_BG)
        d.text((358 - w / 2, y0 + 26), "Credit", font=f_pill,
               fill=CREDIT_TX, anchor="mm")
    # usage bar + grey dot (as in his screenshot)
    d.line([(50, y0 + 56), (336, y0 + 56)], fill=BAR_BG, width=3)
    d.ellipse([336, y0 + 51, 346, y0 + 61], fill=GREY)
    d.text((50, y0 + 68), usage, font=f_sub, fill=GREY)
    d.text((358, y0 + 68), exp, font=f_sub, fill=GREY, anchor="ra")


key_card(y, "HlaYe2_Exp_9_3_2027", True, "0 B / 1500.0 GB",
         "Exp 09/03/2027", False)
y += CARD_H + GAP
key_card(y, "HlaYe_Exp_9_2_2027", False, "0 B / 1000.0 GB",
         "Exp 09/02/2027", False)
y += CARD_H + GAP
key_card(y, "SAW-SG", False, "0 B / 1500.0 GB", "No expiry", True)
y += CARD_H + GAP
key_card(y, "BoZaw", False, "0 B / 1500.0 GB", "No expiry", True)
y += CARD_H + GAP
key_card(y, "SawTin", False, "0 B / 200.0 GB", "No expiry", False)
y += CARD_H + GAP

# Bottom action bar (replaces the Add key FAB in selection mode)
by = y + 4
d.line([(0, by), (W, by)], fill=BORDER, width=1)
d.text((16, by + 18), "2 selected", font=f_bar, fill=WHITE)
# Cancel (outline) + Delete (red)
cancel_w = d.textlength("Cancel", font=f_bar) + 28
delete_w = d.textlength("Delete", font=f_bar) + 28
dx1 = 374 - delete_w
d.rounded_rectangle([dx1, by + 8, 374, by + 48], radius=10, fill=RED)
d.text(((dx1 + 374) // 2, by + 28), "Delete", font=f_bar, fill=WHITE,
       anchor="mm")
cx1 = dx1 - 10 - cancel_w
d.rounded_rectangle([cx1, by + 8, cx1 + cancel_w, by + 48], radius=10,
                    outline=GREY, width=1)
d.text((cx1 + cancel_w / 2, by + 28), "Cancel", font=f_bar, fill=GREY,
       anchor="mm")

img = img.crop((0, 0, W, by + 56))
img.save("/home/hatch/workspace/khp-outline-manager/v1012-bulkdelete-sample.png")
print("saved v1012-bulkdelete-sample.png")
