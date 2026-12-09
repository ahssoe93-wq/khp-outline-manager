#!/usr/bin/env python3
"""v1.0.15 candidate sample — Share key card in BURMESE (no QR).
User 2026-12-10 ~02:43: 'can you Arrange in burmese ?' then
'must work if you say you can'. Burmese renders with Noto Sans
Myanmar + libraqm (verified: PIL features raqm True), so shaping is
correct. Labels in Burmese; brand, key name, server pill and
Telegram handle stay English (they are names). Note keeps 'link /
copy / paste / Outline app' in English inside the Burmese sentence,
as Myanmar users write it.
Example key MoeZaw / JP-FREE / 500 GB / Exp 12/12/2026.
390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

MY = "/usr/share/fonts/truetype/noto/"
DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_brand = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 19)
f_pill = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 14)
f_name = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 30)
f_lab = ImageFont.truetype(MY + "NotoSansMyanmar-Regular.ttf", 15)
f_val = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_note = ImageFont.truetype(MY + "NotoSansMyanmar-Regular.ttf", 14)
f_note_en = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_foot = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)

BG = (8, 13, 8)
CARD = (30, 34, 38)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
LINE = (70, 76, 80)

W = 390
CW, CX0 = 330, 30

img = Image.new("RGB", (W, 500), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "Share key card — Burmese", font=f_title, fill=WHITE)

cy = 56
card_h = 360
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

def draw_mixed(x, y, runs):
    # runs: [(text, font, fill)] — Burmese runs use the Myanmar font,
    # Latin runs use DejaVu. Noto Sans Myanmar has no Latin glyphs.
    for text, font, fill in runs:
        d.text((x, y), text, font=font, fill=fill)
        x += d.textlength(text, font=font)
    return x


ry = cy + 124
d.line([CX0 + 20, ry, CX0 + CW - 20, ry], fill=LINE, width=1)
ry += 16
rows = (("သက်တမ်း", "12/12/2026"), ("ဒေတာ", "500 GB"))
lab_w = max(d.textlength(l, font=f_lab) +
            d.textlength(" :", font=f_val) for l, _ in rows)
val_x = CX0 + 20 + lab_w + 24
for label, value in rows:
    draw_mixed(CX0 + 20, ry, [(label, f_lab, GREY), (" :", f_val, GREY)])
    d.text((val_x, ry), value, font=f_val, fill=WHITE)
    ry += 32

draw_mixed(CX0 + 20, ry + 10, [
    ("မက်ဆေ့ချ်ထဲက ", f_note, GREY),
    ("link", f_note_en, GREY),
    (" ကို ", f_note, GREY),
    ("copy", f_note_en, GREY),
    (" ကူးပြီး", f_note, GREY),
])
draw_mixed(CX0 + 20, ry + 32, [
    ("Outline app", f_note_en, GREY),
    (" ထဲမှာ ", f_note, GREY),
    ("paste", f_note_en, GREY),
    (" ထည့်ပါ", f_note, GREY),
    (".", f_note_en, GREY),
])

fy = cy + card_h - 44
d.line([CX0 + 20, fy - 14, CX0 + CW - 20, fy - 14], fill=LINE, width=1)
d.text((CX0 + 20, fy), "Telegram : @KHP25", font=f_foot, fill=LIME)

img = img.crop((0, 0, W, cy + card_h + 12))
img.save("/home/hatch/workspace/khp-outline-manager/v1015-sharecard-my-sample.png")
print("saved v1015-sharecard-my-sample.png")
