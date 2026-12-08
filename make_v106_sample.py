#!/usr/bin/env python3
"""Samples for v1.0.6 (user 2026-12-08 17:13-17:24) — confirmed understanding:
1. v106-main-sample.png — NO gaps: search, sort, summary tight together.
   Sort row = 4 EQUAL boxes Newest/Expiry/Usage/Credit (bare labels, no
   'Sort:' inside a chip). Summary: '• Sales : 2 keys = 11,000 ks' /
   '• Credit : 1 Key = 10,000 ks' with Sales + Credit underlined (tappable).
2. v106-sales-sample.png — tap Sales -> dialog, grouped by term:
   '1. 1 month x 2 = 8000 ks ( 2M )' where ( 2M ) = TOTAL months (confirmed
   by his 'yes' 17:24).
3. v106-credit-sample.png — tap Credit -> dialog, one row per person with a
   Paid button beside each; tapping Paid removes them from the credit list.
   '1. MinZaw ( 1M ) = 4000 ks' / '2. Kyaw Oo ( 3M ) = 10000 ks'.
Real numbers from his SG-FREE screenshots. 390px wide, dark + neon green.
PNG only — no app code touched.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 20)
f_search = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_key = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_meta = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 12)
f_chip = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_sum = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_sumb = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_row = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_paid = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 12)
f_dlg = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 18)
f_add = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_badge = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 11)

BG = (8, 13, 8)
BOX = (24, 33, 24)
CARD = (20, 28, 20)
DLG = (30, 42, 30)
LIME = (57, 255, 20)
AMBER = (251, 191, 36)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
MUTED = (110, 120, 110)
DARKTXT = (0, 0, 0)
BORDER = (60, 70, 60)
BAR_BG = (45, 55, 45)
DIM = (0, 0, 0)


def top_bar(d, title, sub):
    for yy in [26, 33, 40]:
        d.line([(16, yy), (34, yy)], fill=GREY, width=2)
    d.text((46, 22), title, font=f_title, fill=WHITE)
    # refresh icon (circle arrow-ish) + 3-dot menu, right side
    d.arc([302, 24, 326, 48], start=40, end=330, fill=LIME, width=2)
    d.polygon([(320, 22), (328, 30), (318, 32)], fill=LIME)
    for yy in [26, 33, 40]:
        d.ellipse([352, yy - 2, 356, yy + 2], fill=GREY)
    d.ellipse([46, 56, 56, 66], fill=LIME)
    d.text((62, 54), sub, font=f_sub, fill=GREY)


def search_box(d, y=88, h=44):
    d.rounded_rectangle([14, y, 376, y + h], radius=10, outline=BORDER,
                        width=1, fill=BOX)
    # magnifier
    d.ellipse([28, y + 14, 40, y + 26], outline=GREY, width=2)
    d.line([(38, y + 24), (44, y + 30)], fill=GREY, width=2)
    d.text((52, y + h // 2), "Search keys or paste a key link\u2026",
           font=f_search, fill=GREY, anchor="lm")
    return y + h


def sort_row_4(d, y):
    """'Sort:' label + 4 EQUAL boxes: Newest (selected) / Expiry / Usage / Credit."""
    d.text((14, y + 8), "Sort:", font=f_chip, fill=GREY)
    x0, total_w = 62, 376 - 62
    gap = 6
    bw = (total_w - 3 * gap) // 4
    labels = ["Newest", "Expiry", "Usage", "Credit"]
    x = x0
    for lab in labels:
        sel = lab == "Newest"
        if sel:
            d.rounded_rectangle([x, y, x + bw, y + 32], radius=9, fill=LIME)
            d.text((x + bw / 2, y + 16), lab, font=f_chip, fill=DARKTXT,
                   anchor="mm")
        else:
            d.rounded_rectangle([x, y, x + bw, y + 32], radius=9, fill=BOX,
                                outline=BORDER, width=1)
            d.text((x + bw / 2, y + 16), lab, font=f_chip, fill=GREY,
                   anchor="mm")
        x += bw + gap
    return y + 32


def summary_line(d, y):
    """Two lines; 'Sales' and 'Credit' underlined = tappable."""
    # line 1: bullet + Sales (underlined) + rest
    x = 14
    d.text((x, y), "\u2022 ", font=f_sum, fill=GREY)
    x += d.textlength("\u2022 ", font=f_sum)
    d.text((x, y), "Sales", font=f_sumb, fill=WHITE)
    w = d.textlength("Sales", font=f_sumb)
    d.line([(x, y + 17), (x + w, y + 17)], fill=LIME, width=1)
    x += w
    d.text((x, y), " : 2 keys = 11,000 ks", font=f_sum, fill=GREY)
    # line 2
    y2 = y + 22
    x = 14
    d.text((x, y2), "\u2022 ", font=f_sum, fill=GREY)
    x += d.textlength("\u2022 ", font=f_sum)
    d.text((x, y2), "Credit", font=f_sumb, fill=WHITE)
    w = d.textlength("Credit", font=f_sumb)
    d.line([(x, y2 + 17), (x + w, y2 + 17)], fill=AMBER, width=1)
    x += w
    d.text((x, y2), " : 1 Key = 10,000 ks", font=f_sum, fill=GREY)
    return y2 + 20


def thin_card(d, y, name, used_txt, exp_txt, h=86, credit=False):
    if credit:
        d.rounded_rectangle([14, y, 376, y + h], radius=12, fill=CARD,
                            outline=LIME, width=2)
    else:
        d.rounded_rectangle([14, y, 376, y + h], radius=12, fill=CARD)
    d.text((28, y + 12), name, font=f_key, fill=WHITE)
    if credit:
        bw = d.textlength("Credit", font=f_badge) + 16
        d.rounded_rectangle([362 - bw, y + 12, 362, y + 34], radius=6,
                            fill=AMBER)
        d.text((362 - bw / 2, y + 23), "Credit", font=f_badge,
               fill=DARKTXT, anchor="mm")
    bar_y = y + 38
    d.rounded_rectangle([28, bar_y, 362, bar_y + 6], radius=3, fill=BAR_BG)
    d.text((28, y + 54), used_txt, font=f_meta, fill=GREY)
    d.text((362, y + 54), exp_txt, font=f_meta, fill=GREY, anchor="ra")
    return y + h


def fab(d, y):
    d.rounded_rectangle([228, y, 376, y + 52], radius=26, fill=LIME)
    d.text((302, y + 26), "+ Add key", font=f_add, fill=DARKTXT, anchor="mm")


# ---------------- Sample 1: main screen, no gaps ----------------
W, H = 390, 660
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)
top_bar(d, "SG-FREE", "Online \u2022 7 keys")
y = search_box(d)
y = sort_row_4(d, y + 8)
y = summary_line(d, y + 8)
y += 8
cards = [
    ("HlaTin", "0 B used of 1500.0 GB", "Exp 08/03/2027", True),
    ("SawKin", "0 B used of 1000.0 GB", "Exp 08/02/2027", False),
    ("kyawmin", "1.6 MB used of 400.0 GB", "Exp 08/01/2027", False),
    ("Key 13", "0 B used \u2022 No GB limit", "No expiry", False),
]
for name, used_txt, exp_txt, credit in cards:
    y = thin_card(d, y, name, used_txt, exp_txt, credit=credit)
    y += 10
fab(d, 596)
img.save("/home/hatch/workspace/khp-outline-manager/v106-main-sample.png")
print("saved v106-main-sample.png")

# ---------------- Sample 2: Sales detail dialog ----------------
W2, H2 = 390, 460
img = Image.new("RGB", (W2, H2), BG)
d = ImageDraw.Draw(img)
# dimmed list behind
overlay = Image.new("RGB", (W2, H2), (4, 7, 4))
img.paste(overlay, (0, 0))
d = ImageDraw.Draw(img)
top_bar(d, "SG-FREE", "Online \u2022 7 keys")
y = search_box(d)
y = sort_row_4(d, y + 8)
y = summary_line(d, y + 8)
# dialog
dx0, dy0, dx1 = 28, 150, 362
rows = ["1.  1 month \u00d7 2 = 8000 ks ( 2M )",
        "2.  2 month \u00d7 1 = 7000 ks ( 2M )"]
dy1 = dy0 + 56 + len(rows) * 44 + 52
d.rounded_rectangle([dx0 + 4, dy0 + 4, dx1 + 4, dy1 + 4], radius=16,
                    fill=(0, 0, 0))
d.rounded_rectangle([dx0, dy0, dx1, dy1], radius=16, fill=DLG,
                    outline=BORDER, width=1)
d.text((dx0 + 20, dy0 + 16), "Sales", font=f_dlg, fill=WHITE)
d.line([(dx0 + 20, dy0 + 50), (dx1 - 20, dy0 + 50)], fill=BORDER, width=1)
yy = dy0 + 62
for r in rows:
    d.text((dx0 + 20, yy), r, font=f_row, fill=WHITE)
    yy += 44
d.text((dx1 - 20, dy1 - 34), "Close", font=f_paid, fill=LIME, anchor="ra")
img.save("/home/hatch/workspace/khp-outline-manager/v106-sales-sample.png")
print("saved v106-sales-sample.png")

# ---------------- Sample 3: Credit detail dialog with Paid ----------------
W3, H3 = 390, 480
img = Image.new("RGB", (W3, H3), BG)
d = ImageDraw.Draw(img)
overlay = Image.new("RGB", (W3, H3), (4, 7, 4))
img.paste(overlay, (0, 0))
d = ImageDraw.Draw(img)
top_bar(d, "SG-FREE", "Online \u2022 7 keys")
y = search_box(d)
y = sort_row_4(d, y + 8)
y = summary_line(d, y + 8)
dx0, dy0, dx1 = 28, 150, 362
rows = [("1.  MinZaw ( 1M ) = 4000 ks", True),
        ("2.  Kyaw Oo ( 3M ) = 10000 ks", True)]
dy1 = dy0 + 56 + len(rows) * 48 + 52
d.rounded_rectangle([dx0 + 4, dy0 + 4, dx1 + 4, dy1 + 4], radius=16,
                    fill=(0, 0, 0))
d.rounded_rectangle([dx0, dy0, dx1, dy1], radius=16, fill=DLG,
                    outline=BORDER, width=1)
d.text((dx0 + 20, dy0 + 16), "Credit", font=f_dlg, fill=WHITE)
d.line([(dx0 + 20, dy0 + 50), (dx1 - 20, dy0 + 50)], fill=BORDER, width=1)
yy = dy0 + 64
for r, _ in rows:
    d.text((dx0 + 20, yy), r, font=f_row, fill=WHITE)
    # Paid button, right side
    bw, bh = 62, 30
    bx1 = dx1 - 20
    bx0 = bx1 - bw
    by0 = yy - 4
    d.rounded_rectangle([bx0, by0, bx1, by0 + bh], radius=15, fill=LIME)
    d.text(((bx0 + bx1) / 2, by0 + bh / 2), "Paid", font=f_paid,
           fill=DARKTXT, anchor="mm")
    yy += 48
d.text((dx1 - 20, dy1 - 34), "Close", font=f_paid, fill=LIME, anchor="ra")
img.save("/home/hatch/workspace/khp-outline-manager/v106-credit-sample.png")
print("saved v106-credit-sample.png")
