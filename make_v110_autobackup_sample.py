#!/usr/bin/env python3
"""v1.0.11 candidate sample — Auto backup (Telegram) settings, TWO bots.
User 2026-12-09 ~13:06: 'TG BOT ID က မင်း တစ်ခုပဲထည့်ထားပေးတယ်,
နောက်တစ်ခုပါထည့်ပေးပါ' + 'Bot token / Chat ID ရော နှစ်ခုတော့ထည့်ထားပေး,
လိုအပ်ရင် ထပ်တိုးနိုင်ဖို့ + လေးပါထည့်ထားပေး'.
Design: Bot 1 (Bot token + Chat ID) + Bot 2 (Bot token + Chat ID) +
'+ Add bot' button to add more entries. Each bot sends the backup to
its paired Chat ID (his 3X-UI pattern: two bots -> two accounts).
Fields show hints only — no real values in the sample.
390px wide, dark + neon green. PNG only — no app code touched.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 18)
f_head = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_body = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_hint = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_btn = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)

BG = (8, 13, 8)
SURFACE = (30, 42, 30)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
BORDER = (60, 70, 60)
DARK = (0, 0, 0)

W, H = 390, 470
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)


def field(y0, hint, masked=False):
    y1 = y0 + 44
    d.rounded_rectangle([16, y0, 374, y1], radius=12, fill=SURFACE,
                        outline=BORDER, width=1)
    text = "••••••••••" if masked else hint
    color = WHITE if masked else GREY
    d.text((32, (y0 + y1) // 2), text, font=f_hint, fill=color,
           anchor="lm")


def section(y0, label):
    d.text((16, y0), label, font=f_head, fill=WHITE)
    return y0 + 28


d.text((16, 16), "Auto backup (Telegram)", font=f_title, fill=WHITE)
# ON/OFF toggle row (ON)
d.text((16, 62), "Auto backup", font=f_body, fill=WHITE, anchor="lm")
d.rounded_rectangle([310, 48, 374, 78], radius=15, fill=LIME)
d.ellipse([344, 52, 370, 74], fill=WHITE)

y = section(104, "Bot 1")
field(y, "Bot token", masked=True)
field(y + 52, "Chat ID")
y = section(y + 104, "Bot 2")
field(y, "Bot token", masked=True)
field(y + 52, "Chat ID")

# + Add bot (outlined)
ay0, ay1 = 372, 412
d.rounded_rectangle([16, ay0, 374, ay1], radius=12, outline=LIME, width=2)
d.text((195, (ay0 + ay1) // 2), "+ Add bot", font=f_btn, fill=LIME,
       anchor="mm")
# Backup now (filled)
by0, by1 = 420, 460
d.rounded_rectangle([16, by0, 374, by1], radius=12, fill=LIME)
d.text((195, (by0 + by1) // 2), "Backup now", font=f_btn, fill=DARK,
       anchor="mm")

img.save("/home/hatch/workspace/khp-outline-manager/v110-autobackup-sample.png")
print("saved v110-autobackup-sample.png")
