#!/usr/bin/env python3
"""v1.0.15 candidate sample — server tabs, PINNED ONLY (Item 25 rev).
User 2026-12-10 ~03:07, replying to the 2-tab sample: 'this is only
2 servers, if there are more it might not be convenient. Or show
only the pinned servers. Mostly pin 3 server. Often 4. So that you
can arrange how to set the boxes.'
Revised design: the tab row shows ONLY pinned servers, as separate
boxes in one row — 4 boxes fit (SG-FREE selected lime, others dark);
if more servers are pinned, the row scrolls sideways. Unpinned
servers stay in the drawer under All servers. TH-FREE / SG-TEST are
EXAMPLE names for the 3rd/4th pinned slots — the real tabs will be
whichever servers he pins. Real values: SG-FREE 30 keys, 14.5 MB.
English only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_head = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 22)
f_tab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_search = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_sum = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_name = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_note = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)

BG = (8, 13, 8)
CARD = (30, 34, 38)
FIELD = (58, 62, 66)
TAB_BG = (40, 44, 48)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)

W = 390
img = Image.new("RGB", (W, 540), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "Server tabs — pinned only", font=f_title, fill=WHITE)
y = 48
d.text((16, y), "KHP Outline Manager", font=f_head, fill=WHITE)
y += 40

# Four separate boxes, one per pinned server; row scrolls if more.
names = ["SG-FREE", "JP-FREE", "TH-FREE", "SG-TEST"]
bw, gap = 83, 8
x = 16
for i, name in enumerate(names):
    sel = i == 0
    fill = LIME if sel else TAB_BG
    col = (0, 0, 0) if sel else GREY
    d.rounded_rectangle([x, y, x + bw, y + 44], radius=12, fill=fill)
    tw = d.textlength(name, font=f_tab)
    d.text((x + (bw - tw) / 2, y + 13), name, font=f_tab, fill=col)
    x += bw + gap
y += 44 + 10
d.text((16, y), "Pinned servers only — row scrolls if more",
       font=f_note, fill=GREY)
y += 13 + 12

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
img.save("/home/hatch/workspace/khp-outline-manager/v1015-servertabs2-sample.png")
print("saved v1015-servertabs2-sample.png")
