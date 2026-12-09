#!/usr/bin/env python3
"""v1.0.13 candidate sample — Add Key dialog fits ONE screen, no scroll.
User 2026-12-09 ~17:33, with two screenshots: the Add Key dialog is
too tall — 'Don't count', TG, VIBER and the buttons need scrolling.
He wants EVERYTHING visible at once, in the state of his image 1.
Redesign (compact, nothing removed):
- Preset rows 64dp -> ~40px, tighter text.
- Custom GB + Custom price share ONE row (half width each) — saves a
  whole field height.
- Fields a little shorter, gaps tightened, checkbox rows compact.
- Everything else kept: Key name, 3 presets, Edit presets, Custom
  expiry date, Credit, Don't count, TG, VIBER, Cancel, Create & Copy.
390px wide (his phone width). PNG only — no app code touched.
"""
from PIL import Image, ImageDraw, ImageFont

DEJAVU = "/usr/share/fonts/truetype/dejavu/"
f_title = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 22)
f_field = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 16)
f_field15 = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_label = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_preset = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_link = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_check = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 14)
f_btn = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)

BG = (8, 13, 8)
DIALOG = (56, 56, 64)
FIELD = (42, 42, 50)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
PLACEHOLDER = (140, 140, 150)
BORDER = (110, 110, 120)
DARK = (0, 0, 0)

W, H = 390, 800
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)

# Dialog: hugs the content — everything fits, no scroll.
DX0, DX1, DY0, DY1 = 16, 374, 12, 700
d.rounded_rectangle([DX0, DY0, DX1, DY1], radius=24, fill=DIALOG)

X = 36          # inner left
XR = 354        # inner right


def field(y0, y1, x0=X, x1=XR, placeholder=""):
    d.rounded_rectangle([x0, y0, x1, y1], radius=10, fill=FIELD,
                        outline=BORDER, width=1)
    d.text((x0 + 16, (y0 + y1) // 2), placeholder, font=f_field,
           fill=PLACEHOLDER, anchor="lm")


def checkbox(y, label, x=X):
    d.rounded_rectangle([x, y, x + 20, y + 20], radius=4, outline=GREY,
                        width=2)
    d.text((x + 30, y + 10), label, font=f_check, fill=GREY, anchor="lm")


def calendar_icon(cx, cy):
    # tiny calendar glyph at the right of the expiry field
    d.rounded_rectangle([cx - 10, cy - 9, cx + 10, cy + 10], radius=2,
                        outline=GREY, width=2)
    d.line([(cx - 10, cy - 3), (cx + 10, cy - 3)], fill=GREY, width=2)
    d.line([(cx - 5, cy - 12), (cx - 5, cy - 7)], fill=GREY, width=2)
    d.line([(cx + 5, cy - 12), (cx + 5, cy - 7)], fill=GREY, width=2)


y = 36
d.text((X, y), "Add key", font=f_title, fill=WHITE)

# Key name
y = 84
field(y, y + 48, placeholder="Key name *")

# Preset (compact rows)
y = 148
d.text((X, y), "Preset", font=f_label, fill=WHITE)
y = 176
for label, price in [("1M • 400 GB", "4,000 Ks"),
                     ("2M • 1000 GB", "7,000 Ks"),
                     ("3M • 1500 GB", "10,000 Ks")]:
    d.text((X, y), label, font=f_preset, fill=WHITE)
    d.text((XR, y), price, font=f_preset, fill=LIME, anchor="ra")
    y += 40
y = 296
d.text((X, y), "Edit presets", font=f_link, fill=LIME)

# Custom
y = 324
d.text((X, y), "Custom", font=f_label, fill=WHITE)
y = 352
# GB + price share one row (half width each)
field(y, y + 48, x0=X, x1=190, placeholder="Custom GB")
field(y, y + 48, x0=200, x1=XR, placeholder="Custom price")
y = 412
field(y, y + 48, placeholder="Custom expiry date")
calendar_icon(XR - 26, y + 24)

# Checkboxes (compact rows)
y = 480
checkbox(y, "Credit - customer pays later")
y = 518
checkbox(y, "Don't count this key as a sale")
y = 556
checkbox(y, "TG")
checkbox(y, "VIBER", x=200)

# Buttons: Cancel sits LEFT of the pill, never under it.
y = 620
btn_text = "Create & Copy"
bw = d.textlength(btn_text, font=f_btn) + 44
bx0 = XR - bw
d.text((bx0 - 20, y + 26), "Cancel", font=f_btn, fill=LIME, anchor="rm")
d.rounded_rectangle([bx0, y, XR, y + 52], radius=26, fill=LIME)
d.text(((bx0 + XR) // 2, y + 26), btn_text, font=f_btn, fill=DARK,
       anchor="mm")

img.save("/home/hatch/workspace/khp-outline-manager/v1013-addkey-fit-sample.png")
print("saved v1013-addkey-fit-sample.png")
