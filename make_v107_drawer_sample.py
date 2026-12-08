#!/usr/bin/env python3
"""Drawer sample for v1.0.7 Daily Sales placement (user 2026-12-09 01:12).
His proposal: put 'Daily sales' in the drawer menu, UNDER 'All servers'.
'Daily sales' = the daily summary history (today-only Sales/Credit per
server + past days viewable, like doing accounts once a day).
Also: record + show each key's creation date+time in the daily history.
390px wide, dark + neon green. PNG only — no app code touched.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_srv = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_srv2 = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_menu = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 16)
f_add = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 16)

BG = (8, 13, 8)
DRAWER = (14, 18, 14)
LIME = (57, 255, 20)
GREEN_PILL = (46, 96, 46)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
MUTED = (110, 120, 110)
DIVIDER = (50, 58, 50)

W, H = 390, 800
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)

# sliver of the key list behind, right edge (like his screenshot)
d.rounded_rectangle([352, 660, 390, 712], radius=26, fill=LIME)
d.text((371, 686), "+", font=f_title, fill=(0, 0, 0), anchor="mm")

# drawer panel
d.rectangle([0, 0, 340, H], fill=DRAWER)
d.text((28, 52), "KHP Outline Manager", font=f_title, fill=WHITE)

# server rows
d.text((28, 128), "JP-FREE", font=f_srv, fill=WHITE)
d.text((312, 128), "0 B", font=f_srv2, fill=GREY, anchor="ra")
# SG-FREE selected pill
d.rounded_rectangle([14, 176, 326, 240], radius=32, fill=GREEN_PILL)
d.text((36, 208), "\u2713", font=f_srv, fill=LIME, anchor="lm")
d.text((66, 208), "SG-FREE", font=f_srv, fill=WHITE, anchor="lm")
d.text((312, 208), "13.3 MB", font=f_srv2, fill=GREY, anchor="rm")

# + Add server
d.text((28, 272), "+", font=f_add, fill=LIME)
d.text((56, 272), "Add server", font=f_add, fill=LIME)

# divider
d.line([(0, 322), (340, 322)], fill=DIVIDER, width=1)

# menu item: All servers (magnifier)
y = 356
d.ellipse([30, y + 2, 44, y + 16], outline=GREY, width=2)
d.line([(42, y + 14), (48, y + 20)], fill=GREY, width=2)
d.text((62, y), "All servers", font=f_menu, fill=WHITE)

# menu item: Daily sales (calendar icon) — NEW, under All servers
y = 424
d.rounded_rectangle([30, y + 2, 48, y + 20], radius=2, outline=GREY,
                    width=1)
d.line([(30, y + 7), (48, y + 7)], fill=GREY, width=1)
d.line([(35, y), (35, y + 5)], fill=GREY, width=1)
d.line([(43, y), (43, y + 5)], fill=GREY, width=1)
d.text((62, y), "Daily sales", font=f_menu, fill=WHITE)

# menu item: About (i in circle)
y = 492
d.ellipse([30, y, 50, y + 20], outline=GREY, width=2)
d.text((40, y + 10), "i", font=f_menu, fill=GREY, anchor="mm")
d.text((62, y), "About", font=f_menu, fill=WHITE)

img.save("/home/hatch/workspace/khp-outline-manager/v107-drawer-sample.png")
print("saved v107-drawer-sample.png")
