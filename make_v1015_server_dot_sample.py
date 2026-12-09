#!/usr/bin/env python3
"""v1.0.15 candidate sample — online dot per server on All servers.
User 2026-12-10 ~02:30, replying to Muse's 4 suggestions: 'Show
sample if you are ok' for the online dot idea.
Design: a small dot before each server name on the All servers
screen — green = online, grey = offline — so a dead server is
visible without opening it. Real values from his screenshots:
JP-FREE 6 keys / 862.8 kB, SG-FREE 30 keys / 14.5 MB (both online).
The grey dot is shown only in the legend line, not on a real server.
English only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_head = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 22)
f_srv = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 16)
f_search = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)

BG = (8, 13, 8)
CARD = (30, 34, 38)
FIELD = (58, 62, 66)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)

W = 390
img = Image.new("RGB", (W, 420), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "All servers — online dot", font=f_title,
       fill=WHITE)
y = 46
d.text((16, y), "Green = online, grey = offline", font=f_lab, fill=LIME)
y += 30

# Header + search (simplified).
d.text((16, y), "KHP Outline Manager", font=f_head, fill=WHITE)
y += 40
d.rounded_rectangle([16, y, 374, y + 48], radius=12, fill=FIELD)
d.text((32, y + 14), "Search keys or paste a key link...",
       font=f_search, fill=GREY)
y += 48 + 14


def server_card(y0, name, sub, online=True):
    h = 84
    d.rounded_rectangle([16, y0, 374, y0 + h], radius=16, fill=CARD)
    dot = LIME if online else GREY
    d.ellipse([32, y0 + 22, 46, y0 + 36], fill=dot)
    d.text((56, y0 + 14), name, font=f_srv, fill=WHITE)
    d.text((56, y0 + 46), sub, font=f_sub, fill=GREY)
    return y0 + h + 12


y = server_card(y, "JP-FREE", "6 keys  \u2022  862.8 kB")
y = server_card(y, "SG-FREE", "30 keys  \u2022  14.5 MB")

# Legend for the grey state (no real server is offline).
d.ellipse([32, y + 4, 44, y + 16], fill=GREY)
d.text((52, y), "Grey dot = offline server", font=f_lab, fill=GREY)
y += 30

img = img.crop((0, 0, W, y + 8))
img.save("/home/hatch/workspace/khp-outline-manager/v1015-server-dot-sample.png")
print("saved v1015-server-dot-sample.png")
