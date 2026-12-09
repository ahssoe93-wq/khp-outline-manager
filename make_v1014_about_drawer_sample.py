#!/usr/bin/env python3
"""v1.0.14 candidate sample — About update button + drawer version.
User 2026-12-09 ~20:02 (screenshots 3 and 4):
- About dialog: add a "check for update" button in the empty
  top-right area; if an update exists, install from there too.
- Drawer header: write the version at the top-right.
English only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_about = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 22)
f_body = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_btn = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 12)
f_ver = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)

BG = (8, 13, 8)
DIALOG = (38, 42, 48)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
DIM = (120, 128, 120)
BORDER = (60, 70, 60)

W = 390
img = Image.new("RGB", (W, 560), BG)
d = ImageDraw.Draw(img)

# ---- About dialog mock ----
d.text((16, 12), "About dialog — Check update button", font=f_lab, fill=LIME)
y = 44
d.rounded_rectangle([40, y, 350, y + 190], radius=20, fill=DIALOG)
d.text((60, y + 16), "About", font=f_about, fill=WHITE)
# compact pill button, top-right of the dialog
btn_text = "Check update"
bw = d.textlength(btn_text, font=f_btn) + 22
bx1, by0 = 330, y + 20
d.rounded_rectangle([bx1 - bw, by0, bx1, by0 + 30], radius=15,
                    outline=LIME, width=2)
d.text((bx1 - bw / 2, by0 + 15), btn_text, font=f_btn, fill=LIME,
       anchor="mm")
d.text((60, y + 66), "KHP Outline Manager", font=f_body, fill=WHITE)
d.text((60, y + 96), "Version 1.0.13", font=f_sub, fill=GREY)
d.text((60, y + 130), "Developed by", font=f_sub, fill=GREY)
d.text((60, y + 152), "KHP25", font=f_body, fill=WHITE)
y += 190 + 24

# ---- Drawer header mock ----
d.text((16, y), "Drawer header — version at top-right", font=f_lab,
       fill=LIME)
y += 28
d.rectangle([0, y, W, y + 120], fill=(12, 16, 12))
d.text((16, y + 14), "KHP Outline Manager", font=f_body, fill=WHITE)
d.text((374, y + 16), "v1.0.13", font=f_ver, fill=LIME, anchor="ra")
d.text((16, y + 52), "JP-FREE", font=f_sub, fill=WHITE)
d.text((374, y + 52), "14.7 MB", font=f_sub, fill=GREY, anchor="ra")
d.rounded_rectangle([16, y + 80, 374, y + 112], radius=16, fill=(30, 60, 30))
d.text((30, y + 96), "SG-FREE", font=f_sub, fill=WHITE, anchor="lm")
d.text((360, y + 96), "1.0 MB", font=f_sub, fill=GREY, anchor="rm")
y += 120

img = img.crop((0, 0, W, y + 10))
img.save("/home/hatch/workspace/khp-outline-manager/v1014-about-drawer-sample.png")
print("saved v1014-about-drawer-sample.png")
