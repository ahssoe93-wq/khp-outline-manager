#!/usr/bin/env python3
"""Samples for v1.0.3 refinements (user 2026-12-08 14:12) — THIN design.
1. thin-keylist-sample.png — slim search, sort chips (Newest/Expiry/Usage/Name),
   thin key cards showing ONLY Name, usage bar, Usage/Limit, Exp. No pills, no price.
2. key-tap-menu-sample.png — same thin list, first card tapped, popup menu
   Copy / Edit / Delete (Delete red).
3. addkey-name-sample.png — Add key dialog: Name field FIRST, presets, Custom
   with Exp date (dd/mm/yyyy) and Exp time defaulting to the ISSUE time
   (14:12 example), NOT 23:59.
390px wide, dark navy + lime, same style as the earlier samples.
PNG only — no app code touched.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_search = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_key = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_meta = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 12)
f_chip = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_menu = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_add = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_pre = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_price = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_ph = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_btn = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_note = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 12)

BG = (8, 13, 8)
BOX = (24, 33, 24)
CARD = (20, 28, 20)
SEL = (35, 75, 35)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
MUTED = (110, 120, 110)
DARKTXT = (0, 0, 0)
BORDER = (60, 70, 60)
RED = (255, 80, 80)
BAR_BG = (45, 55, 45)

KEYS = [
    ("Simon", 120, 400, "08/03/2027"),
    ("chel", 45, 400, "08/02/2027"),
    ("ThetSoeSan", 210, 1000, "08/01/2027"),
]


def top_bar(d):
    for yy in [26, 33, 40]:
        d.line([(16, yy), (34, yy)], fill=GREY, width=2)
    d.text((46, 24), "Test", font=f_title, fill=WHITE)
    for i, (x0, w) in enumerate([(300, 22), (304, 14), (308, 7)]):
        d.line([(x0, 28 + i * 6), (x0 + w, 28 + i * 6)], fill=GREY, width=2)
    for yy in [26, 33, 40]:
        d.ellipse([352, yy - 2, 356, yy + 2], fill=GREY)


def search_box(d, y=62, h=38):
    d.rounded_rectangle([14, y, 376, y + h], radius=10, fill=BOX)
    d.text((28, y + h // 2), "Search keys...", font=f_search, fill=MUTED,
           anchor="lm")
    return y + h


def sort_chips(d, y):
    labels = ["Newest", "Expiry", "Usage", "Name"]
    x = 14
    for lab in labels:
        sel = lab == "Newest"
        w = d.textlength(lab, font=f_chip) + 24
        if sel:
            d.rounded_rectangle([x, y, x + w, y + 30], radius=15, fill=LIME)
            d.text((x + w / 2, y + 15), lab, font=f_chip, fill=DARKTXT,
                   anchor="mm")
        else:
            d.rounded_rectangle([x, y, x + w, y + 30], radius=15, fill=BOX,
                                outline=BORDER, width=1)
            d.text((x + w / 2, y + 15), lab, font=f_chip, fill=GREY,
                   anchor="mm")
        x += w + 8
    return y + 30


def thin_card(d, y, name, used, limit, exp, h=86, selected=False):
    if selected:
        d.rounded_rectangle([14, y, 376, y + h], radius=12, fill=CARD,
                            outline=LIME, width=2)
    else:
        d.rounded_rectangle([14, y, 376, y + h], radius=12, fill=CARD)
    d.text((28, y + 12), name, font=f_key, fill=WHITE)
    # usage bar (thin, 6px)
    bar_y = y + 38
    d.rounded_rectangle([28, bar_y, 362, bar_y + 6], radius=3, fill=BAR_BG)
    frac = used / limit
    fw = int((362 - 28) * frac)
    if fw > 6:
        d.rounded_rectangle([28, bar_y, 28 + fw, bar_y + 6], radius=3,
                            fill=LIME)
    # Usage/Limit left, Exp right — one thin meta line
    d.text((28, y + 54), f"{used} GB / {limit} GB", font=f_meta, fill=GREY)
    d.text((362, y + 54), f"Exp {exp}", font=f_meta, fill=GREY, anchor="ra")
    return y + h


def fab(d, y=560):
    d.rounded_rectangle([228, y, 376, y + 52], radius=26, fill=LIME)
    d.text((302, y + 26), "+ Add key", font=f_add, fill=DARKTXT, anchor="mm")


# ---------------- Sample 1: thin key list ----------------
W, H = 390, 640
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)
top_bar(d)
y = search_box(d)
y = sort_chips(d, y + 14)
y += 16
for name, used, limit, exp in KEYS:
    y = thin_card(d, y, name, used, limit, exp)
    y += 10
fab(d)
img.save("/home/hatch/workspace/khp-outline-manager/thin-keylist-sample.png")
print("saved thin-keylist-sample.png")

# ---------------- Sample 2: tap menu ----------------
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)
top_bar(d)
y = search_box(d)
y = sort_chips(d, y + 14)
y += 16
card_tops = []
for i, (name, used, limit, exp) in enumerate(KEYS):
    card_tops.append(y)
    y = thin_card(d, y, name, used, limit, exp, selected=(i == 0))
    y += 10
fab(d)
# popup menu under the tapped (first) card, overlapping the 2nd card
mx0, my0, mx1 = 150, card_tops[0] + 88, 362
my1 = my0 + 126
d.rounded_rectangle([mx0 + 4, my0 + 4, mx1 + 4, my1 + 4], radius=12,
                    fill=(0, 0, 0))
d.rounded_rectangle([mx0, my0, mx1, my1], radius=12, fill=(38, 52, 38))
d.text((mx0 + 16, my0 + 12), "Copy", font=f_menu, fill=WHITE)
d.line([(mx0 + 16, my0 + 42), (mx1 - 16, my0 + 42)], fill=BORDER, width=1)
d.text((mx0 + 16, my0 + 54), "Edit", font=f_menu, fill=WHITE)
d.line([(mx0 + 16, my0 + 84), (mx1 - 16, my0 + 84)], fill=BORDER, width=1)
d.text((mx0 + 16, my0 + 96), "Delete", font=f_menu, fill=RED)
img.save("/home/hatch/workspace/khp-outline-manager/key-tap-menu-sample.png")
print("saved key-tap-menu-sample.png")

# ---------------- Sample 3: Add key with Name first ----------------
W3, H3 = 390, 900
img = Image.new("RGB", (W3, H3), BG)
d = ImageDraw.Draw(img)
d.text((14, 18), "Add key", font=f_title, fill=WHITE)
d.text((14, 48), "Test", font=f_sub, fill=GREY)

# Name field FIRST
d.text((14, 82), "Name", font=f_lab, fill=GREY)
d.rounded_rectangle([14, 106, 376, 154], radius=12, fill=BOX,
                    outline=LIME, width=1)
d.text((28, 130), "Key name", font=f_ph, fill=MUTED, anchor="lm")

# Presets
d.text((14, 172), "Preset", font=f_lab, fill=GREY)
presets = [("1M  •  400 GB", "4,000 Ks", True),
           ("2M  •  1000 GB", "7,000 Ks", False),
           ("3M  •  1500 GB", "10,000 Ks", False)]
y = 196
for label, price, sel in presets:
    fill = SEL if sel else BOX
    out = LIME if sel else BORDER
    d.rounded_rectangle([14, y, 376, y + 48], radius=12, fill=fill,
                        outline=out, width=2)
    d.text((28, y + 24), label, font=f_pre, fill=WHITE, anchor="lm")
    if sel:
        d.text((296, y + 24), "\u2713", font=f_pre, fill=LIME, anchor="mm")
    d.text((362, y + 24), price, font=f_price, fill=LIME, anchor="rm")
    y += 56

# Custom
d.text((14, 372), "Custom", font=f_lab, fill=GREY)
d.text((14, 396), "Custom GB", font=f_lab, fill=GREY)
d.rounded_rectangle([14, 420, 376, 468], radius=12, fill=BOX)
d.text((28, 444), "e.g. 750", font=f_ph, fill=MUTED, anchor="lm")
d.text((14, 484), "Custom expiry date", font=f_lab, fill=GREY)
d.rounded_rectangle([14, 508, 376, 556], radius=12, fill=BOX)
d.text((28, 532), "dd / mm / yyyy", font=f_ph, fill=MUTED, anchor="lm")
d.text((14, 572), "Custom expiry time", font=f_lab, fill=GREY)
d.rounded_rectangle([14, 596, 376, 644], radius=12, fill=BOX,
                    outline=LIME, width=1)
d.text((28, 620), "14:12", font=f_ph, fill=WHITE, anchor="lm")
d.text((362, 620), "\u2713 issue time", font=f_note, fill=LIME, anchor="rm")
d.text((14, 652), "Defaults to the time the key is issued (now) \u2014 not 23:59",
       font=f_note, fill=LIME)
d.text((14, 684), "Custom price", font=f_lab, fill=GREY)
d.rounded_rectangle([14, 708, 376, 756], radius=12, fill=BOX)
d.text((28, 732), "e.g. 5000", font=f_ph, fill=MUTED, anchor="lm")

by = 772
d.rounded_rectangle([14, by, 376, by + 52], radius=26, fill=LIME)
d.text((195, by + 26), "Create key", font=f_btn, fill=DARKTXT, anchor="mm")
cy = 836
d.rounded_rectangle([14, cy, 376, cy + 48], radius=24, fill=BG,
                    outline=BORDER, width=1)
d.text((195, cy + 24), "Cancel", font=f_btn, fill=WHITE, anchor="mm")

img.save("/home/hatch/workspace/khp-outline-manager/addkey-name-sample.png")
print("saved addkey-name-sample.png")
