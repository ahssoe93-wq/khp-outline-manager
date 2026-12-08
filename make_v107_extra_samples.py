#!/usr/bin/env python3
"""Extra samples for v1.0.7 (user 2026-12-09 01:49 'Show both').
1. v107-expiring-sample.png — 'Expiring soon' screen (drawer item under
   Daily sales): keys expiring in the next 3 days, name + server + expiry
   date + days left, so he can message them to renew before expiry.
   Today = Dec 9, 2026.
2. v107-daily-sales-v2-sample.png — Daily Sales screen with BOTH:
   a Monthly total card on top (December 2026) + a Share button at the
   bottom (one tap copies/sends the sales report as text).
   Month numbers = Dec 8 + Dec 9 from the earlier samples
   (3 keys/22,000 + 5 keys/43,000 = 8 keys, 12 M + 95D, 65,000 ks).
390px wide, dark + neon green. PNG only — no app code touched.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_date = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_key = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_row = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_rowb = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_meta = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 12)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_badge = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 11)
f_btn = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)

BG = (8, 13, 8)
CARD = (20, 28, 20)
DLG = (30, 42, 30)
LIME = (57, 255, 20)
AMBER = (255, 176, 32)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
MUTED = (110, 120, 110)
BORDER = (60, 70, 60)
DARKTXT = (0, 0, 0)

# ---------------- 1. Expiring soon ----------------
W, H = 390, 520
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)
d.text((16, 24), "\u2190", font=f_title, fill=WHITE)
d.text((52, 24), "Expiring soon", font=f_title, fill=WHITE)


def exp_card(d, y, name, server, exp, left):
    d.rounded_rectangle([14, y, 376, y + 86], radius=12, fill=CARD)
    d.text((28, y + 14), name, font=f_key, fill=WHITE)
    d.text((28, y + 56), f"{server} \u2022 Exp {exp}", font=f_meta,
           fill=GREY)
    d.text((362, y + 56), left, font=f_rowb, fill=AMBER, anchor="ra")


exp_card(d, 88, "AungKyaw_Exp_10_12_2026", "SG-FREE", "10/12/2026",
         "Tomorrow")
exp_card(d, 186, "KoHein_Exp_11_12_2026", "JP-FREE", "11/12/2026",
         "2 days left")
exp_card(d, 284, "MinWaiTiun_Exp_12_12_2026", "SG-FREE", "12/12/2026",
         "3 days left")
img.save("/home/hatch/workspace/khp-outline-manager/v107-expiring-sample.png")
print("saved v107-expiring-sample.png")

# ---------------- 2. Daily Sales v2: month total + Share ----------------
W2, H2 = 390, 640
img2 = Image.new("RGB", (W2, H2), BG)
d2 = ImageDraw.Draw(img2)
d2.text((16, 24), "\u2190", font=f_title, fill=WHITE)
d2.text((52, 24), "Daily sales", font=f_title, fill=WHITE)


def month_card(d, y):
    d.rounded_rectangle([14, y, 376, y + 96], radius=12, fill=DLG,
                        outline=BORDER, width=1)
    d.text((30, y + 16), "December 2026", font=f_date, fill=WHITE)
    tx = 30
    d.text((tx, y + 56), "8 keys", font=f_row, fill=GREY)
    tx += d.textlength("8 keys", font=f_row) + 12
    d.text((tx, y + 56), "12 M + 95D", font=f_row, fill=WHITE)
    tx += d.textlength("12 M + 95D", font=f_row) + 12
    d.text((tx, y + 56), "65,000 ks", font=f_rowb, fill=LIME)


def day_card(d, y, date, badge, keys, term, amt):
    d.rounded_rectangle([14, y, 376, y + 96], radius=12, fill=CARD,
                        outline=BORDER, width=1)
    d.text((30, y + 16), date, font=f_date, fill=WHITE)
    if badge:
        bw = d.textlength(badge, font=f_badge) + 16
        d.rounded_rectangle([376 - 46 - bw, y + 16, 376 - 46, y + 38],
                            radius=11, fill=(38, 90, 40))
        d.text((376 - 46 - bw / 2, y + 27), badge, font=f_badge,
               fill=LIME, anchor="mm")
    d.text((360, y + 27), "\u203a", font=f_title, fill=MUTED, anchor="mm")
    tx = 30
    d.text((tx, y + 56), keys, font=f_row, fill=GREY)
    tx += d.textlength(keys, font=f_row) + 12
    d.text((tx, y + 56), term, font=f_row, fill=WHITE)
    tx += d.textlength(term, font=f_row) + 12
    d.text((tx, y + 56), amt, font=f_rowb, fill=LIME)


month_card(d2, 88)
day_card(d2, 200, "Dec 9, 2026", "Today", "5 keys", "7 M + 95D",
         "43,000 ks")
day_card(d2, 312, "Dec 8, 2026", None, "3 keys", "5 M", "22,000 ks")
# Share button at the bottom
by = 440
d2.rounded_rectangle([14, by, 376, by + 52], radius=26, fill=LIME)
d2.text((195, by + 26), "Share", font=f_btn, fill=DARKTXT, anchor="mm")
img2.save("/home/hatch/workspace/khp-outline-manager/v107-daily-sales-v2-sample.png")
print("saved v107-daily-sales-v2-sample.png")
