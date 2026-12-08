#!/usr/bin/env python3
"""Sample 3 — LIGHT mode main screen + long-press menu.
Light mode (cream bg, dark text, lime accents) + slim key rows +
long-press popup (Copy / Edit / Delete) + lime + Add key FAB bottom-right.
Real data: server "Test", Key 1, usage unknown. 390px wide.
"""
from PIL import Image, ImageDraw, ImageFont

W, H = 390, 640
DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_search = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_key = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 17)
f_meta = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_menu = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_add = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)

BG = (250, 248, 245)
WHITE = (255, 255, 255)
DARK = (30, 30, 30)
GREY = (110, 110, 110)
MUTED = (140, 140, 140)
LIME = (57, 255, 20)
RED = (200, 40, 40)
DIV = (225, 222, 218)

img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)

# top bar: hamburger + Test + sort + overflow
for yy in [26, 33, 40]:
    d.line([(16, yy), (34, yy)], fill=DARK, width=2)
d.text((46, 24), "Test", font=f_title, fill=DARK)
for i, (x0, w) in enumerate([(300, 22), (304, 14), (308, 7)]):
    d.line([(x0, 28 + i * 6), (x0 + w, 28 + i * 6)], fill=DARK, width=2)
for yy in [26, 33, 40]:
    d.ellipse([352, yy - 2, 356, yy + 2], fill=DARK)
# search box
d.rounded_rectangle([14, 62, 376, 104], radius=12, fill=WHITE)
d.text((28, 83), "Search keys...", font=f_search, fill=MUTED, anchor="lm")
# slim key row
d.text((14, 128), "Key 1", font=f_key, fill=DARK)
d.text((14, 154), "Usage unknown", font=f_meta, fill=GREY)
d.line([(14, 182), (376, 182)], fill=DIV, width=1)

# long-press menu card (shadow + white card)
d.rounded_rectangle([118, 208, 338, 334], radius=12, fill=(220, 218, 214))
d.rounded_rectangle([112, 202, 332, 328], radius=12, fill=WHITE)
d.text((132, 222), "Copy", font=f_menu, fill=DARK)
d.line([(132, 250), (312, 250)], fill=DIV, width=1)
d.text((132, 266), "Edit", font=f_menu, fill=DARK)
d.line([(132, 294), (312, 294)], fill=DIV, width=1)
d.text((132, 308), "Delete", font=f_menu, fill=RED)

# FAB bottom-right
d.rounded_rectangle([228, 560, 376, 612], radius=26, fill=LIME)
d.text((302, 586), "+ Add key", font=f_add, fill=DARK, anchor="mm")

img.save("/home/hatch/workspace/khp-outline-manager/light-longpress-sample.png")
print("saved light-longpress-sample.png")
