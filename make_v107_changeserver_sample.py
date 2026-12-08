#!/usr/bin/env python3
"""Samples for KHP Outline Manager: Change server / Move key
(user 2026-12-09 ~03:12, SG-FREE screenshot with Aung_Exp_9_1_2027).

Flow: tap key -> centered card menu -> 'Change server' -> server list
(all servers in the app) -> pick one (e.g. JP-FREE) -> new key created
on that server IMMEDIATELY, old key deleted. New key keeps the SAME
name, SAME password, SAME expiry date (remaining days), and REMAINING
GB (limit minus used) — decided 2026-12-09 ~03:14 ('လက်ကျန် GB DATE
အတိုင်းပြရမှာပေါ့ဟ။ အဲ့လိုမဟုတ်ရင် ဆာဗာပြောင်းသူတွေက တစ်သက်လုံး
သုံးလို့ကုန်တော့မှာမဟုတ်ဘူး'). Badge beside the moved key, like the
TG/VB badges: 'Moved from SG'. Moved key NEVER counts as a new sale.
Real values from his screenshot: Aung_Exp_9_1_2027, 0 B used of 400.0 GB,
Exp 09/01/2027 — remaining 400 GB.
Samples (390px wide, dark + neon green):
1. v107-changeserver-menu-sample.png — centered key card, rows:
   Copy / QR / Edit / Change server / Delete.
2. v107-changeserver-picker-sample.png — 'Change server' dialog:
   SG-FREE (Current), JP-FREE (selected), remaining note, Move button.
3. v107-changeserver-moved-sample.png — key list, Aung with
   'Moved from SG' badge.
PNG only — no app code touched. Design approval only, NOT a build order.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_dlg = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 18)
f_key = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_meta = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 12)
f_lab = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_row = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_rowb = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 14)
f_btn = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_badge = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 11)

BG = (8, 13, 8)
DLG = (30, 42, 30)
CARD = (20, 28, 20)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
MUTED = (110, 120, 110)
DARKTXT = (0, 0, 0)
BORDER = (60, 70, 60)
RED = (255, 90, 90)


def backdrop(d, title="SG-FREE", sub="Online \u2022 5 keys"):
    for yy in [26, 33, 40]:
        d.line([(16, yy), (34, yy)], fill=(70, 78, 70), width=2)
    d.text((46, 22), title, font=f_title, fill=(90, 98, 90))
    d.ellipse([46, 56, 56, 66], fill=(70, 90, 70))
    d.text((62, 54), sub, font=f_sub, fill=(90, 98, 90))
    y = 92
    for _ in range(3):
        d.rounded_rectangle([14, y, 376, y + 86], radius=12, fill=(14, 19, 14))
        y += 98


# ---------------- Sample 1: key centered card with Change server ----------
W, H = 390, 560
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)
backdrop(d)
# dim overlay
overlay = Image.new("RGBA", (W, H), (0, 0, 0, 175))
img = Image.alpha_composite(img.convert("RGBA"), overlay)
d = ImageDraw.Draw(img)
cx0, cy0, cx1 = 45, 150, 345
rows = ["Copy", "QR", "Edit", "Change server", "Delete"]
rh = 52
cy1 = cy0 + 20 + len(rows) * rh + 20
d.rounded_rectangle([cx0 + 4, cy0 + 4, cx1 + 4, cy1 + 4], radius=16,
                    fill=(0, 0, 0, 255))
d.rounded_rectangle([cx0, cy0, cx1, cy1], radius=16, fill=DLG + (255,),
                    outline=BORDER + (255,), width=1)
d.text((cx0 + 20, cy0 + 18), "Aung_Exp_9_1_2027", font=f_key, fill=WHITE)
y = cy0 + 56
for i, label in enumerate(rows):
    if i == 3:
        d.text((cx0 + 20, y + 12), label, font=f_rowb, fill=LIME)
    elif label == "Delete":
        d.text((cx0 + 20, y + 12), label, font=f_row, fill=RED)
    else:
        d.text((cx0 + 20, y + 12), label, font=f_row, fill=WHITE)
    if i < len(rows) - 1:
        d.line([(cx0 + 20, y + rh), (cx1 - 20, y + rh)],
               fill=BORDER + (255,), width=1)
    y += rh
img.convert("RGB").save(
    "/home/hatch/workspace/khp-outline-manager/v107-changeserver-menu-sample.png")
print("saved v107-changeserver-menu-sample.png")

# ---------------- Sample 2: Change server picker dialog -------------------
W2, H2 = 390, 620
img2 = Image.new("RGBA", (W2, H2), BG + (255,))
d2 = ImageDraw.Draw(img2)
backdrop(d2)
overlay2 = Image.new("RGBA", (W2, H2), (0, 0, 0, 175))
img2 = Image.alpha_composite(img2, overlay2)
d2 = ImageDraw.Draw(img2)
cx0, cy0, cx1 = 30, 170, 360
# title + remaining note + 2 server rows + buttons
cy1 = cy0 + 260
d2.rounded_rectangle([cx0 + 4, cy0 + 4, cx1 + 4, cy1 + 4], radius=16,
                     fill=(0, 0, 0, 255))
d2.rounded_rectangle([cx0, cy0, cx1, cy1], radius=16, fill=DLG + (255,),
                     outline=BORDER + (255,), width=1)
d2.text((cx0 + 20, cy0 + 16), "Change server", font=f_dlg, fill=WHITE)
d2.text((cx0 + 20, cy0 + 48), "Aung_Exp_9_1_2027", font=f_sub, fill=GREY)
d2.text((cx0 + 20, cy0 + 70), "Remaining: 400 GB  \u2022  Exp 9/1/2027",
        font=f_sub, fill=LIME)
y = cy0 + 104
# SG-FREE current (dimmed, not selectable)
d2.rounded_rectangle([cx0 + 20, y, cx1 - 20, y + 46], radius=10,
                     outline=BORDER + (255,), width=1)
d2.text((cx0 + 36, y + 23), "SG-FREE", font=f_row, fill=MUTED, anchor="lm")
d2.text((cx1 - 36, y + 23), "Current", font=f_meta, fill=MUTED, anchor="rm")
y += 56
# JP-FREE selected (lime fill)
d2.rounded_rectangle([cx0 + 20, y, cx1 - 20, y + 46], radius=10,
                     fill=LIME + (255,))
d2.text((cx0 + 36, y + 23), "JP-FREE", font=f_rowb, fill=DARKTXT,
        anchor="lm")
d2.text((cx1 - 36, y + 23), "\u2713", font=f_rowb, fill=DARKTXT, anchor="rm")
y += 62
d2.text((cx1 - 90, y), "Cancel", font=f_btn, fill=LIME, anchor="rm")
d2.text((cx1 - 20, y), "Move", font=f_btn, fill=LIME, anchor="rm")
img2.convert("RGB").save(
    "/home/hatch/workspace/khp-outline-manager/v107-changeserver-picker-sample.png")
print("saved v107-changeserver-picker-sample.png")

# ---------------- Sample 3: moved key with badge --------------------------
W3, H3 = 390, 340
img3 = Image.new("RGB", (W3, H3), BG)
d3 = ImageDraw.Draw(img3)
for yy in [26, 33, 40]:
    d3.line([(16, yy), (34, yy)], fill=(70, 78, 70), width=2)
d3.text((46, 22), "JP-FREE", font=f_title, fill=WHITE)
d3.ellipse([46, 56, 56, 66], fill=LIME)
d3.text((62, 54), "Online \u2022 5 keys", font=f_sub, fill=GREY)


def key_card(d, y, name, badge, usage, exp):
    d.rounded_rectangle([14, y, 376, y + 86], radius=12, fill=CARD)
    d.text((28, y + 14), name, font=f_key, fill=WHITE)
    nx = 28 + d.textlength(name, font=f_key) + 10
    bw = d.textlength(badge, font=f_badge) + 14
    d.rounded_rectangle([nx, y + 14, nx + bw, y + 36], radius=9, fill=LIME)
    d.text((nx + bw / 2, y + 25), badge, font=f_badge, fill=DARKTXT,
           anchor="mm")
    d.text((28, y + 56), usage, font=f_meta, fill=GREY)
    d.text((362, y + 56), exp, font=f_meta, fill=GREY, anchor="ra")


key_card(d3, 92, "Aung_Exp_9_1_2027", "Moved from SG",
         "0 B used of 400.0 GB", "Exp 09/01/2027")
key_card(d3, 190, "KoHein", "TG",
         "0 B used of 200.0 GB", "Exp 09/01/2027")
img3.save(
    "/home/hatch/workspace/khp-outline-manager/v107-changeserver-moved-sample.png")
print("saved v107-changeserver-moved-sample.png")
