#!/usr/bin/env python3
"""v1.0.15 candidate sample — Settings without the Language section.
User 2026-12-10 ~02:12 (screenshot of Settings, Language circled):
'As far as I tested on my phone, the Burmese language doesn't work.
Remove that Language section.'
So: Language (Burmese / English / System default) goes away entirely;
Appearance becomes the first section. The app stays English.
English only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_head = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 22)
f_sec = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 18)
f_opt = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 17)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)

BG = (8, 13, 8)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
DARK = (0, 0, 0)

W = 390
img = Image.new("RGB", (W, 460), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "Settings — no Language section", font=f_title,
       fill=WHITE)
y = 46
d.text((16, y), "Burmese does not work — English only", font=f_lab,
       fill=LIME)
y += 30

# Settings header
d.text((16, y), "<  Settings", font=f_head, fill=WHITE)
y += 44

# Appearance (now the first section)
d.text((16, y), "Appearance", font=f_sec, fill=WHITE)
y += 34
d.ellipse([52, y + 2, 76, y + 26], outline=LIME, width=2)
d.ellipse([59, y + 9, 69, y + 19], fill=LIME)
d.text((92, y + 2), "Dark", font=f_opt, fill=WHITE)
d.text((170, y + 2), "\u2713", font=f_opt, fill=LIME)
y += 44
d.ellipse([52, y + 2, 76, y + 26], outline=GREY, width=2)
d.text((92, y + 2), "Light", font=f_opt, fill=WHITE)
y += 56

# Security
d.text((16, y), "Security", font=f_sec, fill=WHITE)
y += 34
d.text((16, y), "App lock (PIN)", font=f_opt, fill=WHITE)
d.rounded_rectangle([300, y, 358, y + 28], radius=14, outline=GREY,
                    width=2)
d.ellipse([308, y + 5, 326, y + 23], fill=GREY)
y += 34
d.text((16, y), "Ask for a PIN every time the app opens.",
       font=f_sub, fill=GREY)
y += 44
d.text((16, y), "Hide expired keys", font=f_opt, fill=WHITE)
d.rounded_rectangle([300, y, 358, y + 28], radius=14, outline=GREY,
                    width=2)
d.ellipse([308, y + 5, 326, y + 23], fill=GREY)
y += 56

d.text((16, y), "Key presets", font=f_sec, fill=WHITE)
y += 30

img = img.crop((0, 0, W, y + 8))
img.save("/home/hatch/workspace/khp-outline-manager/v1015-no-language-sample.png")
print("saved v1015-no-language-sample.png")
