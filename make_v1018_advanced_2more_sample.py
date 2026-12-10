#!/usr/bin/env python3
"""Render v1.0.18 advanced functions 4+5 detail sample (English labels only)."""
from PIL import Image, ImageDraw, ImageFont

W = 900
BG = (18, 18, 18)
PANEL = (32, 32, 32)
PANEL_BORDER = (70, 70, 70)
GREEN = (57, 255, 20)
GREY = (150, 150, 150)
DARKGREY = (100, 100, 100)
WHITE = (240, 240, 240)
MUTED = (170, 170, 170)
BLUE = (59, 130, 246)

def font(sz, bold=False):
    p = "/usr/share/fonts/truetype/dejavu/DejaVuSans%s.ttf" % ("-Bold" if bold else "")
    return ImageFont.truetype(p, sz)

img = Image.new("RGB", (W, 1080), BG)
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

# ---- Panel 4: Google Drive backup ----
y0 = 30
panel_label(y0, "4", "Backup to Google Drive")
d.rounded_rectangle([30, 84, W - 30, 300], radius=16, fill=PANEL, outline=PANEL_BORDER, width=2)
d.text((56, 120), "Backup to Google Drive", font=font(26, True), fill=WHITE)
d.text((56, 158), "Also send backups to Drive", font=font(20), fill=MUTED)
toggle(W - 140, 118, True)
d.line([56, 200, W - 56, 200], fill=PANEL_BORDER, width=2)
d.text((56, 228), "Drive folder", font=font(22), fill=MUTED)
d.text((56, 258), "KHP Outline Manager / Backups", font=font(22, True), fill=WHITE)
d.text((56, 330 - 8), "Sign in once with Google", font=font(20), fill=GREY)

# ---- Panel 5: Never used flag ----
y1 = 360
panel_label(y1, "5", "Never used keys")
d.rounded_rectangle([30, 414, W - 30, 640], radius=16, fill=PANEL, outline=PANEL_BORDER, width=2)
d.text((56, 448), "SG-FREE", font=font(26, True), fill=WHITE)
d.text((56, 486), "3 keys never used", font=font(20), fill=GREY)
# key card
d.rounded_rectangle([56, 530, W - 56, 616], radius=12, fill=(45, 45, 45))
d.text((76, 552), "AungAung__11_3_2027", font=font(24, True), fill=WHITE)
# grey pill
pill = "Never used"
tw = d.textlength(pill, font=font(18, True))
px = W - 76 - tw - 44
d.rounded_rectangle([px, 544, px + tw + 44, 576], radius=16, fill=(110, 110, 110))
d.text((px + 22, 560), pill, font=font(18, True), fill=WHITE)
d.text((76, 590), "0 B / 400.0 GB  -  7 days, no use", font=font(20), fill=MUTED)

# note
d.text((30, 700), "4 = Drive gets the same files as Telegram", font=font(22), fill=MUTED)
d.text((30, 736), "5 = 7+ days with 0 usage gets a grey pill", font=font(22), fill=MUTED)

# ---- summary bar ----
d.rounded_rectangle([30, 800, W - 30, 1010], radius=16, fill=PANEL, outline=PANEL_BORDER, width=2)
d.text((56, 836), "Pick any of 1 - 5", font=font(26, True), fill=WHITE)
d.text((56, 880), "1  Backup on key change      2  Move all keys", font=font(22), fill=MUTED)
d.text((56, 916), "3  Daily report 00:00        4  Drive backup", font=font(22), fill=MUTED)
d.text((56, 952), "5  Never used flag", font=font(22), fill=MUTED)

img.save("/home/hatch/workspace/khp-outline-manager/v1018-advanced-2-more-sample.png")
print("saved")
