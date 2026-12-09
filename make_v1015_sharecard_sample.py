#!/usr/bin/env python3
"""v1.0.15 candidate sample — Share key card (key menu item).
User 2026-12-10 ~02:38, replying to Muse's 5 advanced suggestions:
'5. show sample as i cant catch all clearly.'
Design: one ready-to-send image for the customer — QR + key name +
expiry + GB + Telegram contact, so he can send it on Telegram
instead of copying the link by hand. Example key MoeZaw / JP-FREE /
500 GB / Exp 12/12/2026 (from his Add Key screenshot). The QR here
encodes a SAMPLE ss:// link only — layout mockup, not a real key.
English only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
import qrcode
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_brand = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 19)
f_pill = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 14)
f_name = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 30)
f_scan = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_val = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_foot = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)

BG = (8, 13, 8)
CARD = (30, 34, 38)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
LINE = (70, 76, 80)

W = 390
CW, CX0 = 330, 30  # card width / left edge

# Sample-only QR (not a real key link).
qr = qrcode.QRCode(border=1, box_size=7)
qr.add_data("ss://c2hhZG93c29ja3M6c2FtcGxlLXBhc3N3b3Jk@sample.example.com:8388#MoeZaw")
qr.make()
qr_img = qr.make_image(fill_color="black", back_color="white").convert("RGB")
QR = 176
qr_img = qr_img.resize((QR, QR), Image.NEAREST)

img = Image.new("RGB", (W, 700), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "Share key card", font=f_title, fill=WHITE)

cy = 56
card_h = 560
d.rounded_rectangle([CX0, cy, CX0 + CW, cy + card_h], radius=20,
                    fill=CARD)

# Header: brand left, server pill right.
d.text((CX0 + 20, cy + 20), "KHP OUTLINE VPN", font=f_brand, fill=WHITE)
pill = "JP-FREE"
pw = d.textlength(pill, font=f_pill) + 20
d.rounded_rectangle([CX0 + CW - 20 - pw, cy + 20,
                     CX0 + CW - 20, cy + 20 + 28], radius=14, fill=LIME)
d.text((CX0 + CW - 20 - pw + 10, cy + 25), pill, font=f_pill,
       fill=(0, 0, 0))

# Key name.
d.text((CX0 + 20, cy + 66), "MoeZaw", font=f_name, fill=WHITE)

# QR, centered.
d.rounded_rectangle([CX0 + (CW - QR - 16) // 2, cy + 122,
                     CX0 + (CW + QR + 16) // 2, cy + 122 + QR + 16],
                    radius=12, fill=WHITE)
img.paste(qr_img, (CX0 + (CW - QR) // 2, cy + 130))
qy = cy + 122 + QR + 16 + 10
d.text((CX0 + 20, qy), "Scan with the Outline app", font=f_scan,
       fill=GREY)

# Divider + info rows.
ry = qy + 34
d.line([CX0 + 20, ry, CX0 + CW - 20, ry], fill=LINE, width=1)
ry += 16
for label, value in (("Expiry :", "12/12/2026"), ("Data :", "500 GB")):
    d.text((CX0 + 20, ry), label, font=f_lab, fill=GREY)
    d.text((CX0 + 150, ry), value, font=f_val, fill=WHITE)
    ry += 30

# Footer.
fy = cy + card_h - 44
d.line([CX0 + 20, fy - 14, CX0 + CW - 20, fy - 14], fill=LINE, width=1)
d.text((CX0 + 20, fy), "Telegram : @KHP25", font=f_foot, fill=LIME)

img = img.crop((0, 0, W, cy + card_h + 12))
img.save("/home/hatch/workspace/khp-outline-manager/v1015-sharecard-sample.png")
print("saved v1015-sharecard-sample.png")
