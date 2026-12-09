#!/usr/bin/env python3
"""v1.0.15 candidate sample — key list with NO status dot (Item 32).
User 2026-12-10 ~03:31 decided to REMOVE the recently-used dot
function entirely ('that function, since it won't be accurate
anyway, better to just remove it'); ~03:32 sent his JP-FREE
screenshot and said 'Show Sample'.
This redraws his real JP-FREE screen with the dot GONE — plain
usage bar only, nothing at its right end. All rows and values are
his real ones from the 03:32 photo: HeinThuAung 862.0 kB /
1500.0 GB Exp 09/03/2027, HlaYe 0 B / 1000.0 GB Exp 09/02/2027,
SAW-SG + BoZaw 0 B / 1500.0 GB No expiry, SawTin 0 B / 200.0 GB
No expiry; Online 5 keys; Sort Newest; + Add key FAB. English
only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 26)
f_head = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_search = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_sum = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_name = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 17)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_fab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 17)

BG = (8, 13, 8)
CARD = (30, 34, 38)
FIELD = (58, 62, 66)
TAB_BG = (40, 44, 48)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)

W = 390
H = 1080
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)

# ---- Header ----
y = 18
for yy in (y + 8, y + 16, y + 24):
    d.line([16, yy, 38, yy], fill=GREY, width=3)
d.text((52, y - 2), "JP-FREE", font=f_title, fill=WHITE)
d.arc([312, y + 6, 336, y + 30], start=40, end=320, fill=LIME, width=3)
d.polygon([(334, y + 6), (336, y + 16), (326, y + 10)], fill=LIME)
for yy in (y + 8, y + 16, y + 24):
    d.ellipse([362, yy, 368, yy + 6], fill=GREY)
y = 58
d.ellipse([54, y + 4, 66, y + 16], fill=LIME)
d.text((74, y), "Online  •  5 keys", font=f_sum, fill=GREY)
y += 34

# ---- Search box ----
d.rounded_rectangle([16, y, 374, y + 48], radius=12, fill=FIELD)
d.text((32, y + 14), "Search keys or paste a key link...",
       font=f_search, fill=GREY)
y += 48 + 14

# ---- Sort row (auto-fit) ----
d.text((16, y + 10), "Sort:", font=f_sum, fill=GREY)
sort_labels = (("Newest", True), ("Expiry", False),
               ("Usage", False), ("Credit", False))
for fsize in (15, 14, 13, 12):
    fs = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", fsize)
    widths = [d.textlength(l, font=fs) + 24 for l, _ in sort_labels]
    total = 62 + sum(widths) + 8 * (len(widths) - 1)
    if total <= 374:
        break
sx = 62
for (label, sel), w in zip(sort_labels, widths):
    if sel:
        d.rounded_rectangle([sx, y, sx + w, y + 40], radius=12, fill=LIME)
        col = (0, 0, 0)
    else:
        d.rounded_rectangle([sx, y, sx + w, y + 40], radius=12, fill=CARD)
        col = GREY
    d.text((sx + 12, y + 10), label, font=fs, fill=col)
    sx += w + 8
y += 40 + 14


def key_card(y0, name, usage, exp, used=False):
    """Key card with NO status dot — plain usage bar only."""
    h = 104
    d.rounded_rectangle([16, y0, 374, y0 + h], radius=14, fill=CARD)
    d.ellipse([28, y0 + 16, 50, y0 + 38], outline=GREY, width=2)
    nx = 62
    d.text((nx, y0 + 12), name, font=f_name, fill=WHITE)
    by = y0 + 52
    d.rounded_rectangle([nx, by, 362, by + 8], radius=4, fill=FIELD)
    if used:
        d.rounded_rectangle([nx, by, nx + 8, by + 8], radius=4, fill=LIME)
    d.text((nx, y0 + 68), usage, font=f_sub, fill=GREY)
    ew = d.textlength(exp, font=f_sub)
    d.text((362 - ew, y0 + 68), exp, font=f_sub, fill=GREY)
    return y0 + h + 10


y = key_card(y, "HeinThuAung_Exp_9_3_2027", "862.0 kB / 1500.0 GB",
             "Exp 09/03/2027", used=True)
y = key_card(y, "HlaYe_Exp_9_2_2027", "0 B / 1000.0 GB",
             "Exp 09/02/2027")
y = key_card(y, "SAW-SG", "0 B / 1500.0 GB", "No expiry")
y = key_card(y, "BoZaw", "0 B / 1500.0 GB", "No expiry")
y = key_card(y, "SawTin", "0 B / 200.0 GB", "No expiry")

# ---- Add key FAB ----
fab_y = y - 8
fw = 150
d.rounded_rectangle([W - 16 - fw, fab_y, W - 16, fab_y + 56],
                    radius=28, fill=LIME)
d.text((W - 16 - fw + 24, fab_y + 16), "+  Add key", font=f_fab,
       fill=(0, 0, 0))

img = img.crop((0, 0, W, fab_y + 64))
img.save("/home/hatch/workspace/khp-outline-manager/v1015-nodot-sample.png")
print("saved v1015-nodot-sample.png")
