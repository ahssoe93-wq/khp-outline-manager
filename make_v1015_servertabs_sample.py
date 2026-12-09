#!/usr/bin/env python3
"""v1.0.15 candidate sample — server tabs on top (Item 25).
User 2026-12-10 ~03:04, replying to Muse's speedy-workflow
suggestions: '1 \u1000\u1031\u1004\u103a\u1038\u1000\u1031\u1004\u103a\u1038
\u1014\u102c\u1038\u1019\u101c\u100a\u103a\u1001\u103a Sample \u1014\u103a\u1037\u1015\u103c' —
he did not understand the server-tabs idea well, show it.
Design: a two-segment tab row right under the app header, above the
search box — SG-FREE selected (lime fill, black text), JP-FREE
unselected. One tap switches the whole key list to that server; no
drawer needed. Real values: SG-FREE 30 keys, 14.5 MB.
English only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_head = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 22)
f_tab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_search = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_sum = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_name = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)

BG = (8, 13, 8)
CARD = (30, 34, 38)
FIELD = (58, 62, 66)
TAB_BG = (40, 44, 48)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)

W = 390
img = Image.new("RGB", (W, 520), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "Server tabs — one-tap switch", font=f_title, fill=WHITE)
y = 48
d.text((16, y), "KHP Outline Manager", font=f_head, fill=WHITE)
y += 40

# Segmented tab row: SG-FREE selected, JP-FREE not.
d.rounded_rectangle([16, y, 374, y + 44], radius=22, fill=TAB_BG)
d.rounded_rectangle([16, y, 195, y + 44], radius=22, fill=LIME)
d.rectangle([178, y, 195, y + 44], fill=LIME)
for label, x0, x1, col in (("SG-FREE", 16, 195, (0, 0, 0)),
                           ("JP-FREE", 195, 374, GREY)):
    tw = d.textlength(label, font=f_tab)
    d.text(((x0 + x1 - tw) / 2, y + 12), label, font=f_tab, fill=col)
y += 44 + 12

d.rounded_rectangle([16, y, 374, y + 48], radius=12, fill=FIELD)
d.text((32, y + 14), "Search keys or paste a key link...",
       font=f_search, fill=GREY)
y += 48 + 12

d.text((16, y), "SG-FREE  •  Online  •  30 keys  •  14.5 MB",
       font=f_sum, fill=GREY)
y += 22 + 10


def key_card(y0, name, usage, exp):
    h = 78
    d.rounded_rectangle([16, y0, 374, y0 + h], radius=14, fill=CARD)
    d.text((28, y0 + 10), name, font=f_name, fill=WHITE)
    d.rounded_rectangle([28, y0 + 40, 362, y0 + 48], radius=4,
                        fill=FIELD)
    d.rounded_rectangle([28, y0 + 40, 28 + 200, y0 + 48], radius=4,
                        fill=LIME)
    d.text((28, y0 + 54), usage, font=f_sub, fill=GREY)
    d.text((240, y0 + 54), exp, font=f_sub, fill=GREY)
    return y0 + h + 10


y = key_card(y, "MoeZaw_Exp_12_12_2026", "0 B / 500.0 GB",
             "Exp 12/12/2026")
y = key_card(y, "AungThin_Exp_9_3_2027", "0 B / 1500.0 GB",
             "Exp 09/03/2027")

img = img.crop((0, 0, W, y + 8))
img.save("/home/hatch/workspace/khp-outline-manager/v1015-servertabs-sample.png")
print("saved v1015-servertabs-sample.png")
