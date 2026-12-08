#!/usr/bin/env python3
"""Lime vs Neon Green theme comparison sample (user 2026-12-08 14:46).
TOP: Lime #A3E635 (current accent) — BOTTOM: Neon Green #39FF14.
Same thin key card + Add key button in both halves; ONLY the accent differs.
Background: app dark navy #121945. 390px wide. PNG only — no app code touched.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
NOTO = "/usr/share/fonts/truetype/noto/"
f_label = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 19)
f_hex = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 14)
f_key = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_meta = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 12)
f_add = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)

BG = (18, 25, 69)          # app dark navy #121945
CARD = (27, 36, 96)
BAR_BG = (48, 58, 122)
LIME = (163, 230, 53)      # #A3E635 — current accent
NEON = (57, 255, 20)       # #39FF14 — Family Panel neon green
WHITE = (255, 255, 255)
GREY = (170, 180, 205)
DARKTXT = (0, 0, 0)
DIVIDER = (60, 70, 130)


def thin_card(d, y, accent, h=86):
    d.rounded_rectangle([14, y, 376, y + h], radius=12, fill=CARD)
    d.text((28, y + 12), "Simon", font=f_key, fill=WHITE)
    bar_y = y + 38
    d.rounded_rectangle([28, bar_y, 362, bar_y + 6], radius=3, fill=BAR_BG)
    fw = int((362 - 28) * 120 / 400)
    d.rounded_rectangle([28, bar_y, 28 + fw, bar_y + 6], radius=3, fill=accent)
    d.text((28, y + 54), "120 GB / 400 GB", font=f_meta, fill=GREY)
    d.text((362, y + 54), "Exp 08/03/2027", font=f_meta, fill=GREY,
           anchor="ra")
    return y + h


def add_button(d, y, accent):
    d.rounded_rectangle([228, y, 376, y + 52], radius=26, fill=accent)
    d.text((302, y + 26), "+ Add key", font=f_add, fill=DARKTXT, anchor="mm")


def half(d, y0, label, hexcode, accent):
    # color swatch + label
    d.rounded_rectangle([14, y0 + 22, 34, y0 + 42], radius=4, fill=accent)
    d.text((44, y0 + 16), label, font=f_label, fill=WHITE)
    d.text((376, y0 + 22), hexcode, font=f_hex, fill=accent, anchor="ra")
    y = thin_card(d, y0 + 62, accent)
    add_button(d, y + 22, accent)


W, HALF, H = 390, 320, 640
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)

half(d, 0, "Lime \u2014 current", "#A3E635", LIME)
d.line([(14, HALF), (376, HALF)], fill=DIVIDER, width=2)
half(d, HALF, "Neon Green", "#39FF14", NEON)

img.save("/home/hatch/workspace/khp-outline-manager/lime-vs-neon-sample.png")
print("saved lime-vs-neon-sample.png")
