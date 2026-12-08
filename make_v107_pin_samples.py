#!/usr/bin/env python3
"""Pin samples for v1.0.7 (user 2026-12-09 01:58, from his drawer screenshot).
1. v107-server-pin-sample.png — drawer: SG-FREE pinned at top (pin icon),
   JP-FREE below; long-press menu on JP-FREE shown as a CENTERED card with
   Edit / Delete / Pin (a pinned server's menu shows 'Unpin' instead).
2. v107-key-center-sample.png — key list dimmed behind; tap on a key opens
   a CENTERED card with Copy (not 'Copy link') / Edit / Delete.
390px wide, dark + neon green. PNG only — no app code touched.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_srv = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 18)
f_menu = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_menub = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_card = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_meta = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 12)
f_row = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)

BG = (8, 13, 8)
CARD = (20, 28, 20)
DLG = (30, 42, 30)
GREENPILL = (30, 90, 40)
LIME = (57, 255, 20)
RED = (255, 90, 90)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
MUTED = (110, 120, 110)
BORDER = (60, 70, 60)
DARKTXT = (0, 0, 0)


def dim(img, alpha=150):
    ov = Image.new("RGBA", img.size, (0, 0, 0, alpha))
    return Image.alpha_composite(img.convert("RGBA"), ov).convert("RGB")


def pin_icon(d, x, y, s=1.0, color=LIME):
    """Small pushpin: round head + point."""
    d.ellipse([x, y, x + 10 * s, y + 10 * s], fill=color)
    d.polygon([(x + 2 * s, y + 8 * s), (x + 8 * s, y + 8 * s),
               (x + 5 * s, y + 18 * s)], fill=color)


# ---------------- 1. Drawer + pinned server + centered menu ----------------
W, H = 390, 700
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)
d.text((16, 24), "KHP Outline Manager", font=f_title, fill=WHITE)
# pinned SG-FREE pill at top
d.rounded_rectangle([28, 120, 362, 172], radius=26, fill=GREENPILL)
d.text((48, 146), "\u2713", font=f_srv, fill=LIME, anchor="lm")
d.text((78, 146), "SG-FREE", font=f_srv, fill=WHITE, anchor="lm")
pin_icon(d, 196, 138)
d.text((348, 146), "13.2 MB", font=f_row, fill=GREY, anchor="rm")
# JP-FREE row
d.text((44, 210), "JP-FREE", font=f_srv, fill=WHITE)
d.text((348, 210), "0 B", font=f_row, fill=GREY, anchor="rm")
# drawer items
d.text((44, 262), "+ Add server", font=f_menu, fill=LIME)
d.text((44, 302), "All servers", font=f_menu, fill=WHITE)
d.text((44, 342), "Daily sales", font=f_menu, fill=WHITE)
d.text((44, 382), "Expiring soon", font=f_menu, fill=WHITE)
d.text((44, 422), "About", font=f_menu, fill=WHITE)

img = dim(img)
d = ImageDraw.Draw(img)
# centered menu card (long-press on JP-FREE): Copy API URL / Edit Server /
# Rename / Pin / Backup & restore / Delete (destructive last).
# User 2026-12-09 ~02:26: the Settings backup is for ALL servers combined;
# he wants a per-server Backup & restore button in this menu.
cx0, cy0, cx1, cy1 = 85, 200, 305, 552
d.rounded_rectangle([cx0, cy0, cx1, cy1], radius=14, fill=DLG,
                    outline=BORDER, width=1)
d.text((195, cy0 + 26), "JP-FREE", font=f_menub, fill=WHITE, anchor="mm")
d.line([cx0 + 16, cy0 + 48, cx1 - 16, cy0 + 48], fill=BORDER, width=1)
d.text((cx0 + 24, cy0 + 82), "Copy API URL", font=f_menu, fill=WHITE)
d.text((cx0 + 24, cy0 + 126), "Edit Server", font=f_menu, fill=WHITE)
d.text((cx0 + 24, cy0 + 170), "Rename", font=f_menu, fill=WHITE)
pin_icon(d, cx0 + 24, cy0 + 206)
d.text((cx0 + 42, cy0 + 216), "Pin", font=f_menu, fill=WHITE)
d.text((cx0 + 24, cy0 + 258), "Backup & restore", font=f_menu, fill=WHITE)
d.text((cx0 + 24, cy0 + 302), "Delete", font=f_menu, fill=RED)
img.save("/home/hatch/workspace/khp-outline-manager/v107-server-pin-sample.png")
print("saved v107-server-pin-sample.png")

# ---------------- 2. Key list + centered card ----------------
W2, H2 = 390, 700
img2 = Image.new("RGB", (W2, H2), BG)
d2 = ImageDraw.Draw(img2)
d2.text((16, 24), "KHP Outline Manager", font=f_title, fill=WHITE)
# search box
d2.rounded_rectangle([14, 76, 376, 116], radius=10, outline=BORDER,
                     width=1)
d2.text((28, 96), "Search keys...", font=f_row, fill=MUTED, anchor="lm")


def key_card(d, y, name, used, limit, exp):
    d.rounded_rectangle([14, y, 376, y + 84], radius=12, fill=CARD)
    d.text((28, y + 16), name, font=f_card, fill=WHITE)
    d.rounded_rectangle([28, y + 48, 362, y + 54], radius=3, fill=(45, 55, 45))
    d.rounded_rectangle([28, y + 48, 28 + 334 * used / limit, y + 54],
                        radius=3, fill=LIME)
    d.text((28, y + 66), f"Usage {used} GB / {limit} GB", font=f_meta,
           fill=GREY)
    d.text((362, y + 66), f"Exp {exp}", font=f_meta, fill=GREY, anchor="ra")


key_card(d2, 132, "KoHein_Exp_9_1_2027", 120, 400, "09/01/2027")
key_card(d2, 228, "Aung_Exp_9_1_2027", 45, 400, "09/01/2027")
key_card(d2, 324, "MinWaiTiun_Exp_9_1_2027", 210, 400, "09/01/2027")

img2 = dim(img2)
d2 = ImageDraw.Draw(img2)
# centered key card (user 2026-12-09 ~02:13: add 'QR' row — Copy / QR /
# Edit / Delete; tapping QR shows the key's QR code to scan)
cx0, cy0, cx1, cy1 = 55, 250, 335, 494
d2.rounded_rectangle([cx0, cy0, cx1, cy1], radius=14, fill=DLG,
                     outline=BORDER, width=1)
d2.text((195, cy0 + 26), "KoHein_Exp_9_1_2027", font=f_menub, fill=WHITE,
        anchor="mm")
d2.line([cx0 + 16, cy0 + 48, cx1 - 16, cy0 + 48], fill=BORDER, width=1)
d2.text((cx0 + 24, cy0 + 82), "Copy", font=f_menub, fill=LIME)
d2.text((cx0 + 24, cy0 + 126), "QR", font=f_menu, fill=WHITE)
d2.text((cx0 + 24, cy0 + 170), "Edit", font=f_menu, fill=WHITE)
d2.text((cx0 + 24, cy0 + 214), "Delete", font=f_menu, fill=RED)
img2.save("/home/hatch/workspace/khp-outline-manager/v107-key-center-sample.png")
print("saved v107-key-center-sample.png")

# ---------------- 3. Per-server Backup & restore dialog ----------------
W3, H3 = 390, 700
img3 = Image.new("RGB", (W3, H3), BG)
d3 = ImageDraw.Draw(img3)
d3.text((16, 24), "KHP Outline Manager", font=f_title, fill=WHITE)
d3.rounded_rectangle([28, 120, 362, 172], radius=26, fill=GREENPILL)
d3.text((48, 146), "\u2713", font=f_srv, fill=LIME, anchor="lm")
d3.text((78, 146), "SG-FREE", font=f_srv, fill=WHITE, anchor="lm")
pin_icon(d3, 196, 138)
d3.text((348, 146), "13.2 MB", font=f_row, fill=GREY, anchor="rm")
d3.text((44, 210), "JP-FREE", font=f_srv, fill=WHITE)
d3.text((348, 210), "0 B", font=f_row, fill=GREY, anchor="rm")
d3.text((44, 262), "+ Add server", font=f_menu, fill=LIME)
d3.text((44, 302), "All servers", font=f_menu, fill=WHITE)
d3.text((44, 342), "Daily sales", font=f_menu, fill=WHITE)

img3 = dim(img3)
d3 = ImageDraw.Draw(img3)
# centered dialog for this server only
cx0, cy0, cx1, cy1 = 45, 250, 345, 500
d3.rounded_rectangle([cx0, cy0, cx1, cy1], radius=14, fill=DLG,
                     outline=BORDER, width=1)
d3.text((195, cy0 + 26), "JP-FREE", font=f_menub, fill=WHITE, anchor="mm")
d3.text((195, cy0 + 52), "Backup & restore", font=f_row, fill=GREY,
        anchor="mm")
d3.line([cx0 + 24, cy0 + 76, cx1 - 24, cy0 + 76], fill=BORDER, width=1)
# Export button (lime pill)
d3.rounded_rectangle([cx0 + 24, cy0 + 96, cx1 - 24, cy0 + 140], radius=22,
                     fill=LIME)
d3.text((195, cy0 + 118), "Export this server", font=f_menub,
        fill=DARKTXT, anchor="mm")
# Import button (outline pill)
d3.rounded_rectangle([cx0 + 24, cy0 + 152, cx1 - 24, cy0 + 196], radius=22,
                     outline=LIME, width=1)
d3.text((195, cy0 + 174), "Import to this server", font=f_menub, fill=LIME,
        anchor="mm")
d3.text((195, cy0 + 214), "Only this server's keys are in the file.",
        font=f_meta, fill=GREY, anchor="mm")
img3.save("/home/hatch/workspace/khp-outline-manager/v107-server-backup-sample.png")
print("saved v107-server-backup-sample.png")
