#!/usr/bin/env python3
"""v1.0.15 candidate sample — manual 'Backup now' moved up (Item 18).
User 2026-12-10 ~02:46, screenshot of Settings -> Auto backup
(Telegram) with the Daily auto backup row circled: 'Backup
\u1004\u1004\u1000\u102d\u101c\u103a\u1000\u102d\u101a\u103a \u1015\u102d\u102f\u1015\u103a\u1001\u102d\u101a\u103a\u1005\u103a
\u1015\u102d\u102f\u103a\u1001\u103a\u1001\u103a\u1021\u1000\u103a\u1015\u103a\u102d\u1005\u103a
\u1015\u102d\u102f\u103a\u1015\u1021\u103a\u1015\u103a\u1004\u103a\u1021\u1000\u103a\u1015\u103a\u1021\u103a
\u1015\u100c\u102f\u103a\u1000\u1004\u103a \u1015\u1031\u1038\u1005\u103a\u1006\u103a' — he wants to send
the backup himself at any time he chooses, more than once a day.
FACT (verified in code): a 'Backup now' button ALREADY exists and
has NO daily limit — it sends per-server files + the combined
ALL_SERVERS file at once, every tap. But it sits at the very bottom
of the section (after Bot 1, Bot 2, '+ Add bot'), so on his phone it
is scrolled off-screen — that is why he has not seen it. Plan: move
that lime button UP, right under the Daily auto backup toggle, and
add a 'Last sent :' line under it. Nothing else moves.
English only (DejaVu has no Burmese glyphs). 390px wide, PNG only.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_head = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 17)
f_row = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 16)
f_hint = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_btn = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_field = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 16)
f_last = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)

BG = (8, 13, 8)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
FIELD = (20, 24, 28)
BORDER = (90, 96, 100)
TOG_OFF = (90, 96, 100)

W = 390
img = Image.new("RGB", (W, 640), BG)
d = ImageDraw.Draw(img)

d.text((16, 12), "Backup now — moved up", font=f_title, fill=WHITE)
y = 48
d.rounded_rectangle([16, y, 374, y + 44], radius=22, outline=BORDER,
                    width=1)
d.text((32, y + 12), "Import full backup (JSON)", font=f_btn, fill=LIME)
y += 44 + 18

d.text((16, y), "Auto backup (Telegram)", font=f_head, fill=WHITE)
y += 30

# Daily auto backup row with OFF toggle (as in his screenshot).
d.text((16, y), "Daily auto backup", font=f_row, fill=WHITE)
y += 26
d.text((16, y), "Sends one backup file per server to", font=f_hint,
       fill=GREY)
y += 18
d.text((16, y), "Telegram every day.", font=f_hint, fill=GREY)
# Toggle, right side, vertically centered on the row block.
d.rounded_rectangle([316, y - 34, 374, y - 8], radius=13, fill=TOG_OFF)
d.ellipse([322, y - 31, 342, y - 11], fill=GREY)
y += 26

# NEW placement: lime Backup now button right under the toggle.
d.rounded_rectangle([16, y, 374, y + 48], radius=24, fill=LIME)
label = "Backup now"
d.text(((390 - d.textlength(label, font=f_btn)) / 2, y + 14), label,
       font=f_btn, fill=(0, 0, 0))
y += 48 + 8
d.text((16, y), "Last sent : Never sent yet", font=f_last, fill=GREY)
y += 13 + 20

d.text((16, y), "Bot 1", font=f_head, fill=WHITE)
y += 30
for ph in ("Bot token", "Chat ID"):
    d.rounded_rectangle([16, y, 374, y + 56], radius=8, outline=BORDER,
                        width=1)
    d.text((32, y + 18), ph, font=f_field, fill=GREY)
    y += 56 + 12

img = img.crop((0, 0, W, y + 8))
img.save("/home/hatch/workspace/khp-outline-manager/v1015-backupnow-sample.png")
print("saved v1015-backupnow-sample.png")
