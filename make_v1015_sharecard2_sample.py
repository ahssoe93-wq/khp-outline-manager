#!/usr/bin/env python3
"""v1.0.15 candidate sample — Share key card, REVISED (no QR).
User correction 2026-12-10 ~02:40: 'Outline app က scan မပါပါ' —
the Outline app has NO QR scan, so the QR comes OUT of the card.
Revised design: a compact receipt card — key name + server pill +
Expiry + Data + Telegram contact. The app sends this image TOGETHER
with the ss:// link as text (the customer taps the link to open
Outline); the card itself is the pretty receipt, the link is the key.
Example key MoeZaw / JP-FREE / 500 GB / Exp 12/12/2026.
English only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_brand = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 19)
f_pill = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 14)
f_name = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 30)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_val = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_note = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_foot = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)

BG = (8, 13, 8)
CARD = (30, 34, 38)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
LINE = (70, 76, 80)

W = 390
CW, CX0 = 330, 30

img = Image.new("RGB", (W, 480), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "Share key card — no QR", font=f_title, fill=WHITE)

cy = 56
card_h = 330
d.rounded_rectangle([CX0, cy, CX0 + CW, cy + card_h], radius=20,
                    fill=CARD)

d.text((CX0 + 20, cy + 20), "KHP OUTLINE VPN", font=f_brand, fill=WHITE)
pill = "JP-FREE"
pw = d.textlength(pill, font=f_pill) + 20
d.rounded_rectangle([CX0 + CW - 20 - pw, cy + 20,
                     CX0 + CW - 20, cy + 20 + 28], radius=14, fill=LIME)
d.text((CX0 + CW - 20 - pw + 10, cy + 25), pill, font=f_pill,
       fill=(0, 0, 0))

d.text((CX0 + 20, cy + 66), "MoeZaw", font=f_name, fill=WHITE)

ry = cy + 124
d.line([CX0 + 20, ry, CX0 + CW - 20, ry], fill=LINE, width=1)
ry += 16
for label, value in (("Expiry :", "12/12/2026"), ("Data :", "500 GB")):
    d.text((CX0 + 20, ry), label, font=f_lab, fill=GREY)
    d.text((CX0 + 150, ry), value, font=f_val, fill=WHITE)
    ry += 30

d.text((CX0 + 20, ry + 8), "Copy the link in the message", font=f_note,
       fill=GREY)
d.text((CX0 + 20, ry + 28), "and paste it in the Outline app.", font=f_note,
       fill=GREY)

fy = cy + card_h - 44
d.line([CX0 + 20, fy - 14, CX0 + CW - 20, fy - 14], fill=LINE, width=1)
d.text((CX0 + 20, fy), "Telegram : @KHP25", font=f_foot, fill=LIME)

img = img.crop((0, 0, W, cy + card_h + 12))
img.save("/home/hatch/workspace/khp-outline-manager/v1015-sharecard2-sample.png")
print("saved v1015-sharecard2-sample.png")
