#!/usr/bin/env python3
"""About dialog sample v2 for v1.0.7 (user 2026-12-09 02:07 — his contacts).
About shows: app name + version, 'Developed by Aung Hein Soe (KHP)',
and three contacts (tap opens the link):
  Telegram Channel  @KHP_Premium_KEY  (https://t.me/KHP_Premium_KEY)
  Telegram Account  @KHP25            (https://t.me/KHP25)
  Facebook Page     KHP Outline VPN Premium Keys
                    (https://www.facebook.com/KHPOutlineVpnPremiumKeys)
NO GitHub / source-code link anywhere (his order).
390px wide, dark + neon green. PNG only — no app code touched.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_app = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 17)
f_ver = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_lbl = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 12)
f_val = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_priv = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 12)
f_btn = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)

BG = (8, 13, 8)
DLG = (30, 42, 30)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
MUTED = (110, 120, 110)
BORDER = (60, 70, 60)

W, H = 390, 700
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)
d.text((16, 24), "KHP Outline Manager", font=f_title, fill=(60, 70, 60))
ov = Image.new("RGBA", img.size, (0, 0, 0, 150))
img = Image.alpha_composite(img.convert("RGBA"), ov).convert("RGB")
d = ImageDraw.Draw(img)

x0, y0, x1, y1 = 35, 100, 355, 580
d.rounded_rectangle([x0, y0, x1, y1], radius=14, fill=DLG,
                    outline=BORDER, width=1)
d.text((x0 + 24, y0 + 24), "About", font=f_title, fill=WHITE)
d.text((x0 + 24, y0 + 66), "KHP Outline Manager", font=f_app, fill=WHITE)
d.text((x0 + 24, y0 + 92), "Version 1.0.7", font=f_ver, fill=GREY)
d.line([x0 + 24, y0 + 122, x1 - 24, y0 + 122], fill=BORDER, width=1)
d.text((x0 + 24, y0 + 138), "Developed by", font=f_lbl, fill=MUTED)
d.text((x0 + 24, y0 + 158), "KHP25", font=f_val, fill=WHITE)
d.line([x0 + 24, y0 + 192, x1 - 24, y0 + 192], fill=BORDER, width=1)


def contact(d, y, label, value):
    d.text((x0 + 24, y), label, font=f_lbl, fill=MUTED)
    d.text((x0 + 24, y + 20), value, font=f_val, fill=LIME)


contact(d, y0 + 208, "Telegram Channel", "@KHP_Premium_KEY")
contact(d, y0 + 256, "Telegram Account", "@KHP25")
contact(d, y0 + 304, "Facebook Page", "KHP Outline VPN Premium Keys")
d.line([x0 + 24, y0 + 348, x1 - 24, y0 + 348], fill=BORDER, width=1)
d.text((x0 + 24, y0 + 364),
       "Your Management API URLs are stored\nencrypted on this device only.",
       font=f_priv, fill=GREY)
d.text((x1 - 24, y1 - 20), "Close", font=f_btn, fill=LIME, anchor="rb")
img.save("/home/hatch/workspace/khp-outline-manager/v107-about-sample.png")
print("saved v107-about-sample.png")
