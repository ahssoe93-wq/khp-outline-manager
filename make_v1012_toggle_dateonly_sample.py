#!/usr/bin/env python3
"""v1.0.12 candidate sample — toggle + date-only expiry (no 'Exp').
User 2026-12-09 ~17:25, replying to the toggle+pills sample: 'will
GB and Exp get cramped and look ugly?'
Measured (13px): worst GB text '999.9 MB / 1500.0 GB' is 143px; with
'Exp 09/03/2027' (103px) the gap shrinks to ~10px — tight. Fix: drop
the 'Exp ' word, show the date alone ('09/03/2027', 75px) — the gap
stays ~38px even at worst-case usage. AungLin is shown with
'856.0 MB / 1500.0 GB' ILLUSTRATIVELY (he is really 0 B) to prove
the worst case stays roomy. AungThin disabled as before.
390px wide, dark + neon green. PNG only — no app code touched.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 22)
f_name = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_name15 = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_name14 = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 14)
f_pill = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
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
CREDIT_BG = (101, 67, 33)
CREDIT_TX = (255, 176, 0)
BAR_BG = (50, 60, 50)
BAR_DIM = (38, 46, 38)
SEARCH_BG = (38, 50, 38)
SWITCH_OFF = (90, 100, 90)

SLOT1_RA = 288  # TG/VB fixed slot (v1.0.11)
SLOT2_RA = 358  # Credit fixed slot (v1.0.11)

W = 390
img = Image.new("RGB", (W, 860), BG)
d = ImageDraw.Draw(img)

# Header: SG-FREE + Online • 19 keys (his 12:45 PM screenshot)
d.text((16, 14), "SG-FREE", font=f_title, fill=WHITE)
d.text((16, 46), "● Online • 19 keys", font=f_sub, fill=LIME)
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
d.text((16, y), "• Sales : 1 Key = 7,000 ks  • Credit : 2 keys = 20,000 ks",
       font=f_sub, fill=GREY)
y += 30

CARD_H = 96
GAP = 10


def pill(x1, y0, y1, text, fill, fg):
    w = d.textlength(text, font=f_pill) + 20
    x0 = x1 - w
    d.rounded_rectangle([x0, y0, x1, y1], radius=8, fill=fill)
    d.text(((x0 + x1) // 2, (y0 + y1) // 2), text, font=f_pill, fill=fg,
           anchor="mm")
    return x0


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


def key_card(y0, name, first_pill, credit, usage, exp, enabled=True):
    y1 = y0 + CARD_H
    fill = CARD if enabled else CARD_DIM
    name_col = WHITE if enabled else GREY
    sub_col = GREY if enabled else DIM
    d.rounded_rectangle([16, y0, 374, y1], radius=16, fill=fill,
                        outline=BORDER, width=1)
    # always-visible select circle (approved)
    cx, cy = 32, y0 + 26
    d.ellipse([cx - 8, cy - 8, cx + 8, cy + 8], outline=GREY, width=2)
    # name — auto-fit: shrink 16 -> 15 -> 14 so it never runs under a
    # pill; the limit is the LEFT edge of the nearest pill slot.
    if first_pill:
        limit = SLOT1_RA - (d.textlength(first_pill, font=f_pill) + 20)
    elif credit:
        limit = SLOT2_RA - (d.textlength("Credit", font=f_pill) + 20)
    else:
        limit = 374 - 16
    font = f_name
    for cand in (f_name, f_name15, f_name14):
        if 50 + d.textlength(name, font=cand) <= limit - 6:
            font = cand
            break
    else:
        # Still too long at 14px: ellipsize with a real ellipsis.
        shown = name
        while shown and 50 + d.textlength(shown + "…", font=f_name14) > limit - 6:
            shown = shown[:-1]
        name = shown + "…"
        font = f_name14
    d.text((50, y0 + 12), name, font=font, fill=name_col)
    # fixed pill slots (v1.0.11): slot 2 Credit, slot 1 TG/VB.
    if credit:
        pill(SLOT2_RA, y0 + 12, y0 + 40, "Credit", CREDIT_BG, CREDIT_TX)
    if first_pill:
        pill(SLOT1_RA, y0 + 12, y0 + 40, first_pill, LIME, DARK)
    # usage bar + grey dot (as in his screenshot)
    bar = BAR_BG if enabled else BAR_DIM
    d.line([(50, y0 + 56), (336, y0 + 56)], fill=bar, width=3)
    d.ellipse([336, y0 + 51, 346, y0 + 61], fill=GREY)
    d.text((50, y0 + 68), usage, font=f_sub, fill=sub_col)
    # Exp text, then the ON/OFF switch at the bottom-right.
    d.text((306, y0 + 68), exp, font=f_sub, fill=sub_col, anchor="ra")
    toggle_switch(314, y0 + 64, enabled)


key_card(y, "AungLin_Exp_9_3_2027", "VB", True, "856.0 MB / 1500.0 GB",
         "09/03/2027")
y += CARD_H + GAP
# AungThin DISABLED as the example: switch OFF, card dimmed.
key_card(y, "AungThin_Exp_9_3_2027", "TG", True, "0 B / 1500.0 GB",
         "09/03/2027", enabled=False)
y += CARD_H + GAP
key_card(y, "AungZin_Exp_9_2_2027", None, False, "0 B / 1000.0 GB",
         "09/02/2027")
y += CARD_H + GAP

# Add key FAB (kept — normal state, nothing selected yet)
fab_text = "+  Add key"
fw = d.textlength(fab_text, font=f_fab) + 36
fx0, fy0 = 374 - fw, y + 6
d.rounded_rectangle([fx0, fy0, 374, fy0 + 52], radius=26, fill=LIME)
d.text(((fx0 + 374) // 2, fy0 + 26), fab_text, font=f_fab, fill=DARK,
       anchor="mm")

img = img.crop((0, 0, W, fy0 + 60))
img.save("/home/hatch/workspace/khp-outline-manager/v1012-toggle-dateonly-sample.png")
print("saved v1012-toggle-dateonly-sample.png")
