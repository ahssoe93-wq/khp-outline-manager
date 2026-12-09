#!/usr/bin/env python3
"""v1.0.15 candidate sample — server card stats line (revised).
User 2026-12-10 ~02:33, replying to the online-dot sample ('Good'):
'but i want — SG-FREE / Active : 30 keys   Expired : 9 keys
Usage : 14.5 MB — Exp mean date end and gb usedup.'
So: keep the green online dot; the card's second line becomes three
stats — Active / Expired / Usage. Expired = keys whose date ended OR
whose GB is used up. Real SG-FREE numbers from his message (Active 30,
Expired 9, Usage 14.5 MB). JP-FREE shows its real Active 6 and Usage
862.8 kB; its Expired count is illustrative (0) — the app computes
it live.
English only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_head = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 22)
f_srv = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_search = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)

BG = (8, 13, 8)
CARD = (30, 34, 38)
FIELD = (58, 62, 66)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)

W = 390
img = Image.new("RGB", (W, 440), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "All servers — server stats", font=f_title,
       fill=WHITE)
y = 46
d.text((16, y), "Expired = date ended or GB used up", font=f_lab,
       fill=LIME)
y += 30

d.text((16, y), "KHP Outline Manager", font=f_head, fill=WHITE)
y += 40
d.rounded_rectangle([16, y, 374, y + 48], radius=12, fill=FIELD)
d.text((32, y + 14), "Search keys or paste a key link...",
       font=f_search, fill=GREY)
y += 48 + 14


def stats_line(x0, y0, x1, segments):
    # segments: [(label, value), ...] — labels grey, values white.
    # Auto-fit 14px down to 12px so all three fit on one line.
    for size in (14, 13, 12):
        f = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", size)
        widths = []
        for label, value in segments:
            widths.append(d.textlength(label + " ", font=f) +
                          d.textlength(value, font=f))
        total = sum(widths) + 12 * (len(segments) - 1)
        if total <= x1 - x0:
            break
    x = x0
    for (label, value), w in zip(segments, widths):
        d.text((x, y0), label + " ", font=f, fill=GREY)
        lx = d.textlength(label + " ", font=f)
        d.text((x + lx, y0), value, font=f, fill=WHITE)
        x += w + 12
    return size


def server_card(y0, name, segments, online=True):
    h = 84
    d.rounded_rectangle([16, y0, 374, y0 + h], radius=16, fill=CARD)
    dot = LIME if online else GREY
    d.ellipse([32, y0 + 22, 46, y0 + 36], fill=dot)
    d.text((56, y0 + 14), name, font=f_srv, fill=WHITE)
    stats_line(32, y0 + 48, 358, segments)
    return y0 + h + 12


y = server_card(y, "JP-FREE", [("Active :", "6 keys"),
                                ("Expired :", "0 keys"),
                                ("Usage :", "862.8 kB")])
y = server_card(y, "SG-FREE", [("Active :", "30 keys"),
                                ("Expired :", "9 keys"),
                                ("Usage :", "14.5 MB")])

img = img.crop((0, 0, W, y + 8))
img.save("/home/hatch/workspace/khp-outline-manager/v1015-server-stats-sample.png")
print("saved v1015-server-stats-sample.png")
