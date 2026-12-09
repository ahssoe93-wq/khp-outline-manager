#!/usr/bin/env python3
"""v1.0.15 candidate sample — remove a bot entry (Item 19).
User 2026-12-10 ~02:47, screenshot of Settings -> Auto backup with
the '+ Add bot' button circled: 'Add Bot \u1000\u102d\u102f\u1014\u103a\u1015\u103a\u102d\u1038
\u1021\u1000\u103a\u1000\u103a\u1010\u103d\u1031\u1010\u103a\u101c\u102c\u1005\u101c\u102d\u102f
\u1015\u103b\u1014\u103a\u1016\u103a\u1000\u103a\u1010\u103d\u1031\u1010\u103a\u101c\u102d\u102f
\u1016\u103b\u1014\u103a\u1021\u1000\u103a\u1016\u103b\u1000\u103a\u101b\u102f\u103a\u101c\u103a\u1038
\u1005\u1032\u1005\u100a\u103a\u101c\u1032\u1038\u1016\u102d\u102f\u1037\u1015\u102d\u102f\u1037\u101c\u102d\u102f
\u1015\u102c\u101b\u102f\u1037\u101e\u1036' — as Add Bot adds fields, there
must also be a way to delete them again. Currently there is NO
removal UI at all (a blank entry is only skipped at send time).
Design: a small red '-' circle at the right end of every 'Bot N'
heading removes that entry; the LAST remaining entry cannot be
removed (same guard as the presets rule); removing one entry never
touches the others. English only (DejaVu has no Burmese glyphs).
390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_head = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_btn = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_field = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 16)
f_note = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_minus = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)

BG = (8, 13, 8)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
BORDER = (90, 96, 100)
RED = (255, 70, 70)

W = 390
img = Image.new("RGB", (W, 640), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "Auto backup — remove a bot", font=f_title, fill=WHITE)


def bot_block(y0, name):
    d.text((16, y0), name, font=f_head, fill=WHITE)
    # Small red '-' circle at the right end of the heading.
    cx, cy = 358, y0 + 10
    d.ellipse([cx - 11, cy - 11, cx + 11, cy + 11], outline=RED, width=2)
    d.text((cx - 4, cy - 10), "-", font=f_minus, fill=RED)
    y = y0 + 30
    for ph in ("Bot token", "Chat ID"):
        d.rounded_rectangle([16, y, 374, y + 56], radius=8,
                            outline=BORDER, width=1)
        d.text((32, y + 18), ph, font=f_field, fill=GREY)
        y += 56 + 12
    return y + 8


y = 52
y = bot_block(y, "Bot 1")
y = bot_block(y, "Bot 2")

d.rounded_rectangle([16, y, 374, y + 48], radius=24, outline=BORDER,
                    width=1)
label = "+ Add bot"
d.text(((390 - d.textlength(label, font=f_btn)) / 2, y + 14), label,
       font=f_btn, fill=LIME)
y += 48 + 12
d.text((16, y), "Tap - to remove that bot. The last one stays.",
       font=f_note, fill=GREY)
y += 13 + 8

img = img.crop((0, 0, W, y + 8))
img.save("/home/hatch/workspace/khp-outline-manager/v1015-removebot-sample.png")
print("saved v1015-removebot-sample.png")
