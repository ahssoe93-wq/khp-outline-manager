#!/usr/bin/env python3
"""Samples for KHP Outline Manager v1.0.7 Add key (user 2026-12-09 00:20-00:55).
Confirmed v1.0.7 Add-key scope, all recorded in MEMORY.md:
1. Copied link auto-carries #Name_Exp_D_M_YYYY (e.g. #KoHein_Exp_9_1_2027),
   day/month NEVER zero-padded (customers don't understand 09_01).
2. Key name REQUIRED — empty name + Create & Copy shows 'Key name ...' error.
3. Preset tap = SELECT only (highlight), never auto-creates.
4. Preset selected -> Custom boxes auto-disabled; Custom box tapped ->
   Preset boxes dimmed + disabled (mutually exclusive; tap selected preset
   again to deselect, clear Custom to re-enable Presets).
5. Button renamed 'Create & Copy' — creates the key AND auto-copies its link.
6. ALL Custom time UI removed (time field + hint + 00:00/06:00/12:00/18:00
   quick-picks in Add; time field in Edit too). Expiry auto = chosen date's
   NIGHT 12:00 (09/01/2027 -> Jan 10 00:00, key works the full 9th day);
   Preset keys also expire at night 12:00 of their expiry date.
7. Key-list display name = Name_Exp_D_M_YYYY (e.g. Aung_Exp_9_1_2027).
8. Custom expiry date field opens a CALENDAR picker (no typing dd/mm/yyyy).
9. Under the Credit box, add like the Family Panel picture (user 2026-12-09
   01:45, khp25.com v6.2.61 screenshot): 'Don't count this key as a sale'
   checkbox + TG / VIBER checkboxes side by side. NO subtexts under these
   boxes ('Not counted..' / 'It wont appear..' excluded — confusing).
   Don't-count ticked = NEVER a sale, no matter what (overrides renewal).
   TG/VIBER ticked = small TG/VB badge beside the person's name on the
   key list card (sample 3).
Samples (390px wide, dark + neon green, real values):
1. v107-addkey-preset-sample.png — name typed, 1M preset SELECTED (lime),
   Custom fields greyed/disabled, Credit + Don't count + TG/VIBER,
   Create & Copy button.
2. v107-addkey-calendar-sample.png — Custom active (presets dimmed),
   date field tapped -> calendar popup, Jan 2027, 9th picked.
3. v107-key-badges-sample.png — key list cards with TG / VB badges
   beside the name.
PNG only — no app code touched.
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
f_field = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 15)
f_flab = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 12)
f_btn = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 15)
f_cal = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_calb = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 13)
f_calt = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 16)
f_sub = ImageFont.truetype(DEJAVU + "DejaVuSans.ttf", 13)
f_badge = ImageFont.truetype(DEJAVU + "DejaVuSans-Bold.ttf", 11)

BG = (8, 13, 8)
DLG = (30, 42, 30)
BOX = (24, 33, 24)
CARD = (20, 28, 20)
LIME = (57, 255, 20)
WHITE = (255, 255, 255)
GREY = (150, 160, 150)
MUTED = (110, 120, 110)
DIMTXT = (85, 92, 85)
DIMBORDER = (45, 52, 45)
DARKTXT = (0, 0, 0)
BORDER = (60, 70, 60)
RED = (255, 90, 90)


def backdrop(d, title="SG-FREE", sub="Online \u2022 5 keys"):
    """Dimmed key list behind the dialog."""
    for yy in [26, 33, 40]:
        d.line([(16, yy), (34, yy)], fill=(70, 78, 70), width=2)
    d.text((46, 22), title, font=f_title, fill=(90, 98, 90))
    d.ellipse([46, 56, 56, 66], fill=(70, 90, 70))
    d.text((62, 54), sub, font=f_sub, fill=(90, 98, 90))
    y = 92
    for _ in range(3):
        d.rounded_rectangle([14, y, 376, y + 86], radius=12, fill=(14, 19, 14))
        y += 98


def text_field(d, x, y, w, h, label, value, enabled=True, calendar=False,
               required=False):
    """OutlinedTextField look: label cut into the top border, value inside."""
    outline = BORDER if enabled else DIMBORDER
    d.rounded_rectangle([x, y, x + w, y + h], radius=10, outline=outline,
                        width=1)
    # label patch on the border
    lab = label + (" *" if required else "")
    tw = d.textlength(lab, font=f_flab)
    d.rectangle([x + 10, y - 8, x + 16 + tw, y + 8], fill=DLG)
    d.text((x + 13, y - 8), label, font=f_flab,
           fill=GREY if enabled else DIMTXT)
    if required:
        d.text((x + 13 + d.textlength(label, font=f_flab), y - 8), " *",
               font=f_flab, fill=RED)
    if value:
        d.text((x + 14, y + h / 2), value, font=f_field,
               fill=WHITE if enabled else DIMTXT, anchor="lm")
    else:
        d.text((x + 14, y + h / 2), label, font=f_field,
               fill=MUTED if enabled else DIMTXT, anchor="lm")
    if calendar:
        # tiny calendar glyph, right side
        cx, cy = x + w - 34, y + h / 2 - 9
        d.rounded_rectangle([cx, cy, cx + 18, cy + 17], radius=2,
                            outline=GREY if enabled else DIMTXT, width=1)
        d.line([(cx, cy + 5), (cx + 18, cy + 5)],
               fill=GREY if enabled else DIMTXT, width=1)
        d.line([(cx + 5, cy + 2), (cx + 5, cy + 7)],
               fill=GREY if enabled else DIMTXT, width=1)
        d.line([(cx + 13, cy + 2), (cx + 13, cy + 7)],
               fill=GREY if enabled else DIMTXT, width=1)


def preset_row(d, x, y, w, left, right, state="normal"):
    """state: normal | selected (lime fill) | dimmed (presets disabled)."""
    h = 46
    if state == "selected":
        d.rounded_rectangle([x, y, x + w, y + h], radius=10, fill=LIME)
        d.text((x + 14, y + h / 2), left, font=f_rowb, fill=DARKTXT,
               anchor="lm")
        d.text((x + w - 14, y + h / 2), right, font=f_rowb, fill=DARKTXT,
               anchor="rm")
    else:
        d.text((x + 14, y + h / 2), left, font=f_row,
               fill=WHITE if state == "normal" else DIMTXT, anchor="lm")
        d.text((x + w - 14, y + h / 2), right, font=f_rowb,
               fill=LIME if state == "normal" else DIMTXT, anchor="rm")
    return y + h


def credit_row(d, x, y, w):
    d.rounded_rectangle([x, y + 4, x + 18, y + 22], radius=4, outline=GREY,
                        width=1)
    d.text((x + 28, y + 4), "Credit", font=f_row, fill=WHITE)
    d.text((x + 28, y + 24), "customer pays later", font=f_meta, fill=MUTED)
    return y + 44


def dontcount_row(d, x, y, w):
    """'Don't count this key as a sale' — NO subtext (user: confusing)."""
    h = 48
    d.rounded_rectangle([x, y, x + w, y + h], radius=10, outline=BORDER,
                        width=1)
    d.rounded_rectangle([x + 14, y + 15, x + 32, y + 33], radius=4,
                        outline=GREY, width=1)
    d.text((x + 42, y + h / 2), "Don't count this key as a sale",
           font=f_row, fill=WHITE, anchor="lm")
    return y + h


def tgviber_row(d, x, y, w):
    """TG / VIBER checkboxes side by side — NO subtexts."""
    h = 48
    gap = 12
    bw = (w - gap) // 2
    for i, label in enumerate(["TG", "VIBER"]):
        bx = x + i * (bw + gap)
        d.rounded_rectangle([bx, y, bx + bw, y + h], radius=10,
                            outline=BORDER, width=1)
        d.rounded_rectangle([bx + 14, y + 15, bx + 32, y + 33], radius=4,
                            outline=GREY, width=1)
        d.text((bx + 42, y + h / 2), label, font=f_row, fill=WHITE,
               anchor="lm")
    return y + h


def buttons_row(d, x, y, w):
    """Cancel (text) + Create & Copy (lime pill)."""
    label = "Create & Copy"
    bw = int(d.textlength(label, font=f_btn)) + 36
    bx1 = x + w
    bx0 = bx1 - bw
    d.rounded_rectangle([bx0, y, bx1, y + 48], radius=24, fill=LIME)
    d.text(((bx0 + bx1) / 2, y + 24), label, font=f_btn, fill=DARKTXT,
           anchor="mm")
    d.text((bx0 - 24, y + 24), "Cancel", font=f_btn, fill=LIME, anchor="rm")
    return y + 48


def addkey_dialog(d, y0, name, selected_preset, custom, presets_dimmed):
    """Full Add key dialog. selected_preset: 0/1/2 or None. custom: dict of
    field values (empty = placeholder). Returns bottom y."""
    x0, x1 = 20, 370
    x, w = 40, 310
    y = y0
    d.text((x, y + 14), "Add key", font=f_dlg, fill=WHITE)
    y += 52
    text_field(d, x, y, w, 54, "Key name", name, required=True)
    y += 70
    d.text((x, y), "Preset", font=f_lab, fill=WHITE)
    y += 26
    presets = [("1M \u2022 400 GB", "4,000 Ks"),
               ("2M \u2022 1000 GB", "7,000 Ks"),
               ("3M \u2022 1500 GB", "10,000 Ks")]
    for i, (left, right) in enumerate(presets):
        state = "dimmed" if presets_dimmed else (
            "selected" if selected_preset == i else "normal")
        y = preset_row(d, x, y, w, left, right, state) + 4
    y += 4
    d.text((x, y), "Edit presets", font=f_row, fill=LIME)
    y += 30
    d.text((x, y), "Custom", font=f_lab, fill=WHITE)
    y += 26
    custom_on = selected_preset is None
    text_field(d, x, y, w, 54, "Custom GB", custom.get("gb", ""),
               enabled=custom_on)
    y += 62
    text_field(d, x, y, w, 54, "Custom expiry date",
               custom.get("date", ""), enabled=custom_on, calendar=True)
    y += 62
    text_field(d, x, y, w, 54, "Custom price", custom.get("price", ""),
               enabled=custom_on)
    y += 70
    y = credit_row(d, x, y, w)
    y += 8
    y = dontcount_row(d, x, y, w)
    y += 8
    y = tgviber_row(d, x, y, w)
    y += 8
    y = buttons_row(d, x, y, w)
    y += 20
    # frame drawn last so it sits above field edges
    d.rounded_rectangle([x0, y0, x1, y], radius=16, outline=BORDER, width=1)
    # re-draw title/labels that the frame may have crossed: (frame is only
    # an outline, nothing to fix)
    return y


# ---------------- Sample 1: preset selected, Custom disabled ----------------
W, H = 390, 860
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)
y1 = addkey_dialog(d, 30, "KoHein", selected_preset=0, custom={},
                   presets_dimmed=False)
img.save("/home/hatch/workspace/khp-outline-manager/v107-addkey-preset-sample.png")
print("saved v107-addkey-preset-sample.png, dialog bottom", y1)

# ---------------- Sample 2: custom active + calendar picker ----------------
W2, H2 = 390, 880
img2 = Image.new("RGBA", (W2, H2), BG + (255,))
d2 = ImageDraw.Draw(img2)
y1 = addkey_dialog(d2, 30, "KoHein", selected_preset=None,
                   custom={"gb": "200", "date": "09/01/2027", "price": ""},
                   presets_dimmed=True)
# dim everything, then draw the calendar dialog on top
overlay = Image.new("RGBA", (W2, H2), (0, 0, 0, 175))
img2 = Image.alpha_composite(img2, overlay)
d2 = ImageDraw.Draw(img2)
cx0, cy0, cx1 = 30, 250, 360
# calendar dialog
cal_h = 440
cy1 = cy0 + cal_h
d2.rounded_rectangle([cx0 + 4, cy0 + 4, cx1 + 4, cy1 + 4], radius=16,
                     fill=(0, 0, 0, 255))
d2.rounded_rectangle([cx0, cy0, cx1, cy1], radius=16, fill=DLG + (255,),
                     outline=BORDER + (255,), width=1)
d2.text((cx0 + 20, cy0 + 16), "Select date", font=f_calt, fill=WHITE)
d2.text((cx0 + 20, cy0 + 44), "Sat, Jan 9, 2027", font=f_sub, fill=GREY)
# month header
my = cy0 + 84
d2.text((cx0 + 20, my), "<", font=f_calt, fill=LIME)
d2.text(((cx0 + cx1) / 2, my), "January 2027", font=f_calt, fill=WHITE,
        anchor="ma")
d2.text((cx1 - 20, my), ">", font=f_calt, fill=LIME, anchor="ra")
# weekday header + grid (Sun first; Jan 1 2027 = Friday)
gx0, gx1 = cx0 + 20, cx1 - 20
cw = (gx1 - gx0) / 7
wy = my + 40
for i, wd in enumerate(["S", "M", "T", "W", "T", "F", "S"]):
    d2.text((gx0 + cw * i + cw / 2, wy), wd, font=f_cal, fill=MUTED,
            anchor="ma")
gy = wy + 26
# rows: [None]*5 + [1,2]; 3..9; 10..16; 17..23; 24..30; [31]
rows = [[None, None, None, None, None, 1, 2],
        [3, 4, 5, 6, 7, 8, 9],
        [10, 11, 12, 13, 14, 15, 16],
        [17, 18, 19, 20, 21, 22, 23],
        [24, 25, 26, 27, 28, 29, 30],
        [31, None, None, None, None, None, None]]
for r, row in enumerate(rows):
    for c, day in enumerate(row):
        if day is None:
            continue
        ccx = gx0 + cw * c + cw / 2
        ccy = gy + r * 38 + 15
        if day == 9:
            d2.ellipse([ccx - 17, ccy - 17, ccx + 17, ccy + 17], fill=LIME)
            d2.text((ccx, ccy), "9", font=f_calb, fill=DARKTXT, anchor="mm")
        else:
            d2.text((ccx, ccy), str(day), font=f_cal, fill=WHITE,
                    anchor="mm")
by = gy + 6 * 38 + 12
d2.text((cx1 - 150, by), "Cancel", font=f_btn, fill=LIME, anchor="lm")
d2.text((cx1 - 20, by), "OK", font=f_btn, fill=LIME, anchor="rm")
img2.convert("RGB").save(
    "/home/hatch/workspace/khp-outline-manager/v107-addkey-calendar-sample.png")
print("saved v107-addkey-calendar-sample.png")

# ---------------- Sample 3: key list cards with TG / VB badges -------------
W3, H3 = 390, 340
img3 = Image.new("RGB", (W3, H3), BG)
d3 = ImageDraw.Draw(img3)
for yy in [26, 33, 40]:
    d3.line([(16, yy), (34, yy)], fill=(70, 78, 70), width=2)
d3.text((46, 22), "SG-FREE", font=f_title, fill=WHITE)
d3.ellipse([46, 56, 56, 66], fill=LIME)
d3.text((62, 54), "Online \u2022 5 keys", font=f_sub, fill=GREY)


def key_card(d, y, name, badge, usage, exp):
    d.rounded_rectangle([14, y, 376, y + 86], radius=12, fill=CARD)
    d.text((28, y + 14), name, font=f_key, fill=WHITE)
    # small channel badge right after the name
    nx = 28 + d.textlength(name, font=f_key) + 10
    bw = d.textlength(badge, font=f_badge) + 14
    d.rounded_rectangle([nx, y + 14, nx + bw, y + 36], radius=9, fill=LIME)
    d.text((nx + bw / 2, y + 25), badge, font=f_badge, fill=DARKTXT,
           anchor="mm")
    d.text((28, y + 56), usage, font=f_meta, fill=GREY)
    d.text((362, y + 56), exp, font=f_meta, fill=GREY, anchor="ra")


key_card(d3, 92, "AungKyaw_Exp_9_12_2027", "TG",
         "0 B used of 400.0 GB", "Exp 09/12/2027")
key_card(d3, 190, "KoHein_Exp_9_1_2027", "VB",
         "0 B used of 400.0 GB", "Exp 09/01/2027")
img3.save("/home/hatch/workspace/khp-outline-manager/v107-key-badges-sample.png")
print("saved v107-key-badges-sample.png")
