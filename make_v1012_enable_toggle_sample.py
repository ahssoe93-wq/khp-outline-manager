#!/usr/bin/env python3
"""v1.0.12 candidate sample — per-key ENABLE / DISABLE toggle.
User 2026-12-09 ~17:13: 'the most important part was left out — where
should I put the on/off for a key?'
Placement: a SMALL toggle switch on the key card itself, bottom-right
of the card, after the Exp text — one tap, no menu digging. Always-
visible select circles (approved) stay at the left.
MinZaw is shown DISABLED as the example: switch OFF (grey), card
dimmed. The other keys are ON (lime switch). Tapping the switch
flips the key on/off; the card tap still opens the key menu.
Real data from his JP-FREE screenshot (5:02 PM): 29 keys, Sales 3
keys = 24,000 ks, Credit 2 keys = 20,000 ks.
390px wide, dark + neon green. PNG only — no app code touched.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 22)
f_name = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_sub_small = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 12)
f_sort = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_fab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)

BG = (8, 13, 8)
CARD = (30, 42, 30)
CARD_DIM = (20, 28, 20)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
DIM = (100, 110, 100)
BORDER = (60, 70, 60)
DARK = (0, 0, 0)
BAR_BG = (50, 60, 50)
BAR_DIM = (38, 46, 38)
SEARCH_BG = (38, 50, 38)
SWITCH_OFF = (90, 100, 90)

W = 390
img = Image.new("RGB", (W, 860), BG)
d = ImageDraw.Draw(img)

# Header: JP-FREE + Online • 29 keys (kept as in his screenshot)
d.text((16, 14), "JP-FREE", font=f_title, fill=WHITE)
d.text((16, 46), "● Online • 29 keys", font=f_sub, fill=LIME)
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

# Summary line (kept, real numbers) — shrink if it would overflow.
summary = "• Sales : 3 keys = 24,000 ks  • Credit : 2 keys = 20,000 ks"
font = f_sub if d.textlength(summary, font=f_sub) <= 358 else f_sub_small
d.text((16, y), summary, font=font, fill=GREY)
y += 30

CARD_H = 96
GAP = 10


def toggle_switch(x0, y0, enabled):
    # Small switch, 38x20: ON = lime track, dark thumb right;
    # OFF = grey track, white thumb left.
    x1, y1 = x0 + 38, y0 + 20
    track = LIME if enabled else SWITCH_OFF
    d.rounded_rectangle([x0, y0, x1, y1], radius=10, fill=track)
    if enabled:
        d.ellipse([x1 - 18, y0 + 3, x1 - 4, y1 - 3], fill=DARK)
    else:
        d.ellipse([x0 + 3, y0 + 3, x0 + 17, y1 - 3], fill=WHITE)


def key_card(y0, name, usage, exp, enabled=True):
    y1 = y0 + CARD_H
    fill = CARD if enabled else CARD_DIM
    name_col = WHITE if enabled else GREY
    sub_col = GREY if enabled else DIM
    d.rounded_rectangle([16, y0, 374, y1], radius=16, fill=fill,
                        outline=BORDER, width=1)
    # always-visible select circle (approved)
    cx, cy = 32, y0 + 26
    d.ellipse([cx - 8, cy - 8, cx + 8, cy + 8], outline=GREY, width=2)
    d.text((50, y0 + 12), name, font=f_name, fill=name_col)
    # usage bar + grey dot (as in his screenshot)
    bar = BAR_BG if enabled else BAR_DIM
    d.line([(50, y0 + 56), (336, y0 + 56)], fill=bar, width=3)
    d.ellipse([336, y0 + 51, 346, y0 + 61], fill=GREY)
    d.text((50, y0 + 68), usage, font=f_sub, fill=sub_col)
    # Exp text, then the ON/OFF switch at the bottom-right.
    d.text((306, y0 + 68), exp, font=f_sub, fill=sub_col, anchor="ra")
    toggle_switch(314, y0 + 64, enabled)


key_card(y, "Goe_Exp_9_2_2027", "0 B / 1000.0 GB", "Exp 09/02/2027")
y += CARD_H + GAP
key_card(y, "MOE_Exp_9_3_2027", "0 B / 1500.0 GB", "Exp 09/03/2027")
y += CARD_H + GAP
# MinZaw DISABLED as the example: switch OFF, card dimmed.
key_card(y, "MinZaw", "0 B / 400.0 GB", "No expiry", enabled=False)
y += CARD_H + GAP
key_card(y, "Gyy", "0 B / No GB limit", "No expiry")
y += CARD_H + GAP
key_card(y, "WarTun_Exp_8_2_2027", "0 B / 1000.0 GB", "Exp 08/02/2027")
y += CARD_H + GAP

# Add key FAB (kept — normal state, nothing selected yet)
fab_text = "+  Add key"
fw = d.textlength(fab_text, font=f_fab) + 36
fx0, fy0 = 374 - fw, y + 6
d.rounded_rectangle([fx0, fy0, 374, fy0 + 52], radius=26, fill=LIME)
d.text(((fx0 + 374) // 2, fy0 + 26), fab_text, font=f_fab, fill=DARK,
       anchor="mm")

img = img.crop((0, 0, W, fy0 + 60))
img.save("/home/hatch/workspace/khp-outline-manager/v1012-enable-toggle-sample.png")
print("saved v1012-enable-toggle-sample.png")
