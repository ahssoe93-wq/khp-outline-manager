#!/usr/bin/env python3
"""Render v1.0.19 ideas 6+7 sample (English labels only)."""
from PIL import Image, ImageDraw, ImageFont

W = 900
BG = (18, 18, 18)
PANEL = (32, 32, 32)
PANEL_BORDER = (70, 70, 70)
GREEN = (57, 255, 20)
GREY = (150, 150, 150)
WHITE = (240, 240, 240)
MUTED = (170, 170, 170)

def font(sz, bold=False):
    p = "/usr/share/fonts/truetype/dejavu/DejaVuSans%s.ttf" % ("-Bold" if bold else "")
    return ImageFont.truetype(p, sz)

img = Image.new("RGB", (W, 900), BG)
d = ImageDraw.Draw(img)

def panel_label(y, num, text):
    d.ellipse([30, y, 66, y + 36], fill=GREEN)
    d.text((48, y + 18), num, font=font(20, True), fill=(0, 0, 0), anchor="mm")
    d.text((80, y + 18), text, font=font(24, True), fill=WHITE, anchor="lm")

def toggle(x, y, on=True):
    d.rounded_rectangle([x, y, x + 64, y + 32], radius=16,
                        fill=GREEN if on else (90, 90, 90))
    cx = x + 46 if on else x + 18
    d.ellipse([cx - 13, y + 3, cx + 13, y + 29], fill=WHITE)

# ---- Panel 6: Renew from notification ----
y0 = 30
panel_label(y0, "6", "Renew from notification")
d.rounded_rectangle([30, 84, W - 30, 320], radius=16, fill=PANEL, outline=PANEL_BORDER, width=2)
d.text((56, 116), "KHP Outline Manager", font=font(22, True), fill=WHITE)
d.text((56, 150), "Key expiring in 3 days", font=font(24, True), fill=WHITE)
d.text((56, 188), "AungAung__11_3_2027  -  SG-FREE", font=font(20), fill=MUTED)
# buttons
d.rounded_rectangle([56, 232, 430, 284], radius=24, fill=GREEN)
d.text((243, 258), "Renew 1M", font=font(22, True), fill=(0, 0, 0), anchor="mm")
d.rounded_rectangle([450, 232, W - 56, 284], radius=24, outline=(120, 120, 120), width=2)
d.text((W - 56 - (W - 56 - 450) // 2, 258), "Open app", font=font(22, True), fill=WHITE, anchor="mm")
d.text((56, 350 - 8), "Tap Renew - key extends, counts as a sale", font=font(20), fill=GREY)

# ---- Panel 7: Save backup to phone ----
y1 = 400
panel_label(y1, "7", "Save backup to phone")
d.rounded_rectangle([30, 454, W - 30, 660], radius=16, fill=PANEL, outline=PANEL_BORDER, width=2)
d.text((56, 490), "Save backup to phone", font=font(26, True), fill=WHITE)
d.text((56, 528), "Also save JSON to Downloads", font=font(20), fill=MUTED)
toggle(W - 140, 488, True)
d.line([56, 570, W - 56, 570], fill=PANEL_BORDER, width=2)
d.text((56, 598), "Folder", font=font(22), fill=MUTED)
d.text((56, 628), "Downloads / KHP Backups", font=font(22, True), fill=WHITE)
d.text((56, 700 - 8), "Backup stays on the phone even if Telegram fails", font=font(20), fill=GREY)

# ---- note ----
d.rounded_rectangle([30, 740, W - 30, 850], radius=16, fill=PANEL, outline=PANEL_BORDER, width=2)
d.text((56, 772), "For v1.0.19 - NOT v1.0.18", font=font(26, True), fill=WHITE)
d.text((56, 812), "v1.0.18 stays 10 items, these come next", font=font(22), fill=MUTED)

img.save("/home/hatch/workspace/khp-outline-manager/v1019-ideas-6-7-sample.png")
print("saved")
