#!/usr/bin/env python3
"""KHP-style key-list sample — visibly DIFFERENT from Outline Keeper.

User Dec 8 04:58: "သူလိုမတူအောင်မလုပ်နိုင်ဘူလား" — make the app not
look like Keeper. Differences from Keeper's slim-rows + bottom-sheet:
- key is a big CARD, not a slim row
- usage bar inside the card (lime)
- Copy / Share / QR / Edit as inline chips ON the card (no bottom sheet)
- full-width lime "+ Add key" button
- KHP dark + neon lime #39FF14 (Family Panel style)
Real data: server "Test", Key 1, usage unknown (from his 04:37 screenshot).
390px wide = his phone viewport.
"""
from PIL import Image, ImageDraw, ImageFont

W = 390
DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 12)
f_search = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_key = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 18)
f_meta = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_chip = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_add = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_note = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 11)

BG = (8, 13, 8)
CARD = (24, 33, 24)
BOX = (24, 33, 24)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
MUTED = (110, 120, 110)
TRACK = (44, 54, 44)

H = 560
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)

# --- top bar: back + server name + online ---
d.text((14, 22), "<", font=f_title, fill=GREY)
d.text((38, 20), "Test", font=f_title, fill=WHITE)
d.ellipse([118, 28, 128, 38], fill=LIME)
d.text((134, 22), "Online", font=f_sub, fill=GREY)
d.text((330, 22), "1 key", font=f_sub, fill=GREY)

# --- search box (kept) ---
d.rounded_rectangle([14, 62, 376, 104], radius=12, fill=BOX)
d.text((28, 83), "Search keys...", font=f_search, fill=MUTED, anchor="lm")

# --- sort row (kept, lime outline = selected) ---
y = 122
d.text((14, y + 10), "Sort:", font=f_meta, fill=GREY)
d.rounded_rectangle([62, y, 150, y + 36], radius=18, fill=BOX,
                    outline=LIME, width=2)
d.text((106, y + 18), "Newest", font=f_chip, fill=LIME, anchor="mm")

# --- KEY CARD (the new look: card, not a slim row) ---
cy = 182
d.rounded_rectangle([14, cy, 376, cy + 190], radius=16, fill=CARD,
                    outline=LIME, width=2)
# lime left accent
d.rounded_rectangle([14, cy, 22, cy + 190], radius=8, fill=LIME)
x0 = 38
d.text((x0, cy + 18), "Key 1", font=f_key, fill=WHITE)
d.text((x0, cy + 48), "Usage unknown", font=f_meta, fill=GREY)
# usage bar (empty track — no usage data yet)
d.rounded_rectangle([x0, cy + 78, 352, cy + 88], radius=5, fill=TRACK)
d.text((x0, cy + 100), "No GB limit  •  No expiry", font=f_meta, fill=MUTED)
# inline action chips ON the card (no bottom sheet)
ay = cy + 132
cx = x0
for lab in ["Copy", "Share", "QR", "Edit"]:
    w = d.textlength(lab, font=f_chip) + 28
    d.rounded_rectangle([cx, ay, cx + w, ay + 36], radius=18, fill=BG,
                        outline=LIME, width=1)
    d.text((cx + w / 2, ay + 18), lab, font=f_chip, fill=LIME, anchor="mm")
    cx += w + 8

# --- full-width lime Add key button ---
by = 404
d.rounded_rectangle([14, by, 376, by + 52], radius=14, fill=LIME)
d.text((195, by + 26), "+ Add key", font=f_add, fill=(0, 0, 0), anchor="mm")

# --- caption ---
d.text((195, 500), "KHP style — card + inline actions, no bottom sheet",
       font=f_note, fill=MUTED, anchor="mm")

img.save("/home/hatch/workspace/khp-outline-manager/khp-style-keylist-sample.png")
print("saved")
