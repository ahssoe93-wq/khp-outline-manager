#!/usr/bin/env python3
"""Sample 1 — side-slide drawer (Keeper layout, KHP dark+lime).
User plan: drawer slides from left; app name; server list with selected
highlight + traffic; + Add server; All servers; About at bottom.
Behind it (dimmed): top bar, slim key row, lime + Add key FAB bottom-right.
Real data: server "Test", Key 1, usage unknown. 390px wide.
"""
from PIL import Image, ImageDraw, ImageFont

W, H = 390, 720
DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_dt = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 12)
f_search = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_key = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 17)
f_meta = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_row = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_add = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)

BG = (8, 13, 8)
BOX = (24, 33, 24)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
MUTED = (110, 120, 110)
DARKTXT = (30, 30, 30)

img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)

# ---- main screen behind the drawer ----
# hamburger (3 lines)
for i, yy in enumerate([26, 33, 40]):
    d.line([(16, yy), (34, yy)], fill=GREY, width=2)
d.text((46, 24), "Test", font=f_title, fill=WHITE)
# sort icon: 3 lines decreasing
for i, (x0, w) in enumerate([(300, 22), (304, 14), (308, 7)]):
    d.line([(x0, 28 + i * 6), (x0 + w, 28 + i * 6)], fill=GREY, width=2)
# overflow dots
for yy in [26, 33, 40]:
    d.ellipse([352, yy - 2, 356, yy + 2], fill=GREY)
d.rounded_rectangle([14, 62, 376, 104], radius=12, fill=BOX)
d.text((28, 83), "Search keys...", font=f_search, fill=MUTED, anchor="lm")
d.text((14, 128), "Key 1", font=f_key, fill=WHITE)
d.text((14, 154), "Usage unknown", font=f_meta, fill=GREY)
d.line([(14, 182), (376, 182)], fill=(40, 50, 40), width=1)
# FAB bottom-right
d.rounded_rectangle([228, 640, 376, 692], radius=26, fill=LIME)
d.text((302, 666), "+ Add key", font=f_add, fill=DARKTXT, anchor="mm")

# ---- scrim over everything ----
img = img.convert("RGBA")
scrim = Image.new("RGBA", (W, H), (0, 0, 0, 150))
img = Image.alpha_composite(img, scrim)
d = ImageDraw.Draw(img)

# ---- drawer (left 300px) ----
d.rectangle([0, 0, 300, H], fill=BOX + (255,))
d.text((16, 30), "KHP Outline Manager", font=f_dt, fill=WHITE)
# selected server row
d.rounded_rectangle([12, 76, 288, 124], radius=24, fill=(38, 72, 38, 255))
d.text((28, 100), "\u2713", font=f_row, fill=LIME, anchor="lm")
d.text((56, 100), "Test", font=f_row, fill=WHITE, anchor="lm")
d.text((272, 100), "0 B", font=f_row, fill=GREY, anchor="rm")
# + Add server
d.text((16, 152), "+", font=f_title, fill=WHITE)
d.text((44, 156), "Add server", font=f_row, fill=WHITE)
# bottom: All servers / About
d.line([(0, 596), (300, 596)], fill=(50, 60, 50, 255), width=1)
# magnifier icon
d.ellipse([18, 622, 34, 638], outline=GREY, width=2)
d.line([(31, 635), (38, 642)], fill=GREY, width=2)
d.text((48, 630), "All servers", font=f_row, fill=WHITE)
# info icon
d.ellipse([18, 668, 34, 684], outline=GREY, width=2)
d.text((26, 676), "i", font=f_row, fill=GREY, anchor="mm")
d.text((48, 676), "About", font=f_row, fill=WHITE)

img.convert("RGB").save("/home/hatch/workspace/khp-outline-manager/drawer-sample.png")
print("saved drawer-sample.png")
