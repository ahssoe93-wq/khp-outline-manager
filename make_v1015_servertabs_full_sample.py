#!/usr/bin/env python3
"""v1.0.15 candidate sample — FULL screen, pinned tabs on his photo.
User 2026-12-10 ~03:09, sent his real JP-FREE key-list screenshot
(v1.0.14, 03:09): 'Show full sample using the photo i sent'.
This redraws his whole screen and inserts the pinned-server tab
boxes under the header, above the search box. Current server is
JP-FREE (selected lime); SG-FREE / TH-FREE / SG-TEST are the other
pinned boxes (TH-FREE / SG-TEST example names, as before). All key
rows, values and the Credit summary are his real ones from the
photo: HeinThuAung 861.7 kB / 1500.0 GB Exp 09/03/2027 (recently
used, green dot), HlaYe2 [Credit] 0 B / 1500.0 GB Exp 09/03/2027,
HlaYe 0 B / 1000.0 GB Exp 09/02/2027, SAW-SG 0 B / 1500.0 GB No
expiry, BoZaw 0 B / 1500.0 GB No expiry, SawTin cut off at the
bottom like the photo. Sort Newest selected; summary 'Credit :
1 Key = 10,000 ks'. English only (DejaVu has no Burmese glyphs).
390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 26)
f_head = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_tab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_search = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_sort = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_sum = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_name = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 17)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_pill = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_fab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 17)

BG = (8, 13, 8)
CARD = (30, 34, 38)
FIELD = (58, 62, 66)
TAB_BG = (40, 44, 48)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
DARKGREY = (110, 118, 110)
AMBER = (255, 176, 32)

W = 390
H = 1180
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)

# ---- Header: hamburger, JP-FREE, refresh + menu ----
y = 18
for yy in (y + 8, y + 16, y + 24):
    d.line([16, yy, 38, yy], fill=GREY, width=3)
d.text((52, y - 2), "JP-FREE", font=f_title, fill=WHITE)
# Refresh (lime circular arrow) + vertical dots.
d.arc([312, y + 6, 336, y + 30], start=40, end=320, fill=LIME, width=3)
d.polygon([(334, y + 6), (336, y + 16), (326, y + 10)], fill=LIME)
for yy in (y + 8, y + 16, y + 24):
    d.ellipse([362, yy, 368, yy + 6], fill=GREY)
y = 58
d.ellipse([54, y + 4, 66, y + 16], fill=LIME)
d.text((74, y), "Online  •  6 keys", font=f_sum, fill=GREY)
y += 34

# ---- Pinned server tabs (NEW) ----
names = ["SG-FREE", "JP-FREE", "TH-FREE", "SG-TEST"]
bw, gap = 83, 8
x = 16
for i, name in enumerate(names):
    sel = name == "JP-FREE"
    fill = LIME if sel else TAB_BG
    col = (0, 0, 0) if sel else GREY
    d.rounded_rectangle([x, y, x + bw, y + 40], radius=11, fill=fill)
    tw = d.textlength(name, font=f_tab)
    d.text((x + (bw - tw) / 2, y + 11), name, font=f_tab, fill=col)
    x += bw + gap
y += 40 + 14

# ---- Search box ----
d.rounded_rectangle([16, y, 374, y + 48], radius=12, fill=FIELD)
d.text((32, y + 14), "Search keys or paste a key link...",
       font=f_search, fill=GREY)
y += 48 + 14

# ---- Sort row (auto-fit so all four boxes fit, like his photo) ----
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
y += 40 + 12

# ---- Summary: Credit only, as in his photo ----
d.text((16, y), "• ", font=f_sum, fill=GREY)
cx = 16 + d.textlength("• ", font=f_sum)
d.text((cx, y), "Credit", font=f_sum, fill=WHITE)
d.line([cx, y + 19, cx + d.textlength("Credit", font=f_sum), y + 19],
       fill=GREY, width=1)
cx += d.textlength("Credit", font=f_sum)
d.text((cx, y), " : 1 Key = 10,000 ks", font=f_sum, fill=GREY)
y += 24 + 10


def key_card(y0, name, usage, exp, credit=False, used=False):
    h = 104
    d.rounded_rectangle([16, y0, 374, y0 + h], radius=14, fill=CARD)
    # Always-visible select circle (v1.0.13).
    d.ellipse([28, y0 + 16, 50, y0 + 38], outline=GREY, width=2)
    nx = 62
    d.text((nx, y0 + 12), name, font=f_name, fill=WHITE)
    if credit:
        pw = d.textlength("Credit", font=f_pill) + 20
        d.rounded_rectangle([374 - 16 - pw, y0 + 12,
                             374 - 16, y0 + 12 + 28], radius=6,
                            fill=AMBER)
        d.text((374 - 16 - pw + 10, y0 + 17), "Credit", font=f_pill,
               fill=(0, 0, 0))
    # Usage bar: tiny lime fill when used + status dot at right end.
    by = y0 + 52
    d.rounded_rectangle([nx, by, 362, by + 8], radius=4, fill=FIELD)
    if used:
        d.rounded_rectangle([nx, by, nx + 8, by + 8], radius=4, fill=LIME)
    dot = LIME if used else (200, 205, 200)
    d.ellipse([348, by - 4, 364, by + 12], fill=dot)
    d.text((nx, y0 + 68), usage, font=f_sub, fill=GREY)
    ew = d.textlength(exp, font=f_sub)
    d.text((362 - ew, y0 + 68), exp, font=f_sub, fill=GREY)
    return y0 + h + 10


y = key_card(y, "HeinThuAung_Exp_9_3_2027", "861.7 kB / 1500.0 GB",
             "Exp 09/03/2027", used=True)
y = key_card(y, "HlaYe2_Exp_9_3_2027", "0 B / 1500.0 GB",
             "Exp 09/03/2027", credit=True)
y = key_card(y, "HlaYe_Exp_9_2_2027", "0 B / 1000.0 GB",
             "Exp 09/02/2027")
y = key_card(y, "SAW-SG", "0 B / 1500.0 GB", "No expiry")
y = key_card(y, "BoZaw", "0 B / 1500.0 GB", "No expiry")
# SawTin, cut off at the bottom like the photo.
d.rounded_rectangle([16, y, 374, y + 104], radius=14, fill=CARD)
d.ellipse([28, y + 16, 50, y + 38], outline=GREY, width=2)
d.text((62, y + 12), "SawTin", font=f_name, fill=WHITE)
sawtin_y = y

# ---- Add key FAB (bottom right, overlapping SawTin like the photo) ----
fab_y = sawtin_y + 8
fw = 150
d.rounded_rectangle([W - 16 - fw, fab_y, W - 16, fab_y + 56],
                    radius=28, fill=LIME)
d.text((W - 16 - fw + 24, fab_y + 16), "+  Add key", font=f_fab,
       fill=(0, 0, 0))

img = img.crop((0, 0, W, sawtin_y + 54))
img.save("/home/hatch/workspace/khp-outline-manager/v1015-servertabs-full-sample.png")
print("saved v1015-servertabs-full-sample.png")
