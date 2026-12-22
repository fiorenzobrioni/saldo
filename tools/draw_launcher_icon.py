#!/usr/bin/env python3
"""Draws Saldo's mark: the adaptive icon's three layers and every drawing made from them.

    python3 tools/draw_launcher_icon.py

The mark is THE WALLET (committente, 22 Dec 2026; ADR 53): one white shape, folded over at the
top, and an amber clasp on its right. The money in its containers, which is what Saldo keeps: a
balance for every account, the cash and the cards. The clasp, a tab with a button cut through it,
is what makes the shape a wallet rather than a box. It takes the place of the wallet and the card
of 9 Nov 2026, when the family's marks were redrawn as one series: that one had three shapes to
read, and at a launcher's size its card was a stripe.

The series' rules, the same in every app of the family:
- the badge's ground is the app's own colour, here Baia, the app's turquoise in a deeper tone,
  from its light tone at the upper left to its deep one at the lower right; the symbol is white
  with one amber accent;
- every shape is lit from the upper left: a linear ramp from its light tone at the upper left of
  its box to a darker one at the lower right (the white to its deep tone, which is still nearly
  white, the amber to its base), over the box's larger side; no shadow (the store and the
  launchers add their own);
- the symbol stays inside the keyline, a circle of KEYLINE around the centre: 56 dp of the 72
  that show, so a round mask leaves 8 dp of air all round and no mask of any launcher reaches it;
- where the overlaps meet, a band of the ground keeps the shapes apart, so the themed icon, which
  has one colour, still shows them.

Re-running this script IS the drawing. It writes, into app/src/main/res/drawable:
- ic_launcher_background.xml, ic_launcher_foreground.xml, ic_launcher_monochrome.xml: the
  adaptive icon's three layers;
- ic_stat_saldo.xml: the status-bar icon of every notification, the same wallet in one ink, its
  bands a little wider so they survive at 24 dp, inside the 2 units of air of the system's icons;
- ic_app_mark.xml: the icon in a round mask as one vector (the ground on a disc, the wallet on
  it), for the widgets' "open Saldo" button and their setup card, which draw it as a picture;
- ic_shortcut_expense.xml, ic_shortcut_income.xml, ic_shortcut_transfer.xml: the launcher
  shortcuts' marks, adaptive icons on the launcher icon's own ground, each with its white arrow
  (ic_shortcut_*_foreground.xml), so a launcher gives them the shape it gives every icon. A
  shortcut drawn as a disc kept its shape only under a round mask: under any other the launcher
  shrank it onto a white plate (owner, 9 Nov 2026).
None of them is edited by hand. Only the standard library is used, so any Python 3 runs it.
"""

from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res/drawable"

CENTRE = 54.0
KEYLINE = 28.0  # the symbol's reach from the centre: measured 27.4

# The family's palette, the tones this mark uses: (light, base, deep).
# Baia: the icon's ground only, the app inside keeps its turquoise (committente, 22 Dec 2026; ADR
# 60). A teal has the least chroma of any hue a screen can show, so the app's own tones (00D8DA,
# 00AEB0, 008284) read as washed out beside the family's: lighter than every other ground, and the
# least saturated. Nothing can be added to its chroma; what fills it is depth, down to the
# lightness of the other grounds, which also lifts the white from 2.7:1 to 4.0:1.
BAY = ("00C2C9", "008D94", "006068")
SUN = ("FFD36A", "FDB528", "F28C17")
WHITE = ("FFFFFF", "F4F7FB", "E3EAF4")

CANVAS = "M 0,0 H 108 V 108 H 0 Z"
GROUND_LIGHT_BOX = (18.0, 18.0, 90.0, 90.0)  # the ground lit over the 72 that show

# The drawing, on the 108 grid, then fitted: scaled about the centre, and moved by FIT_SHIFT.
BODY = (29.5, 33.5, 78.0, 75.5)  # the wallet's box: left, top, right, bottom
FLAP = (71.0, 6.0)  # the folded top, short of the body: its right side, and its corner
FOLD = (39.4, 43.4, 4.0)  # the slot under the flap, open on the right: its left end, middle, width
BODY_CORNER = 8.0
CLASP = (60.5, 52.6, 82.0, 68.2, 7.8)  # the tab, out past the wallet's right side
BUTTON = (68.6, 60.4, 2.7)  # the clasp's button, cut through: middle and radius
GAP = 2.4  # the band of the ground round the clasp
FIT_SCALE = 0.902
FIT_SHIFT = (-1.46, -0.45)  # its box centred, the clasp weighing as much as it sticks out

# The status-bar icon: the same drawing at a little over a third of its size, its band, its fold
# and the button wider so they keep at least a unit at 24 dp, centred by its box on the 24-unit
# grid with 2 units of air.
STAT_SCALE = 0.38
STAT_GAP = 3.2
STAT_BUTTON = 3.2
STAT_FOLD = 4.4

# The launcher shortcuts: arrows on the 108 grid, each scaled about its own middle and moved to
# the centre, to a little under half the 72 that show: the shape is all ground, and the glyph
# keeps the air an icon has.
SHORTCUT_GLYPH_SCALE = 0.75
SHORTCUTS = {
    "ic_shortcut_expense.xml": (
        "an arrow down: money going out",
        ["M54,78 L38,56 L50,56 L50,32 L58,32 L58,56 L70,56 Z"],
        (54.0, 55.0),
    ),
    "ic_shortcut_income.xml": (
        "an arrow up: money coming in",
        ["M54,30 L70,52 L58,52 L58,76 L50,76 L50,52 L38,52 Z"],
        (54.0, 53.0),
    ),
    "ic_shortcut_transfer.xml": (
        "two opposing arrows: money moving between accounts",
        ["M34,42 L60,42 L60,34 L76,46 L60,58 L60,50 L34,50 Z", "M74,60 L48,60 L48,52 L32,64 L48,76 L48,68 L74,68 Z"],
        (54.0, 55.0),
    ),
}

HEADER = """<?xml version="1.0" encoding="utf-8"?>
<!-- Written by tools/draw_launcher_icon.py: change the script and run it, never this file.
     {what} -->
"""


def f(v):
    return f"{v:.2f}"


def lit(box):
    """A shape's light: from the upper-left corner of its box to the lower-right one, along the
    diagonal of a square on the box's larger side, so every shape is lit at the same angle."""
    x0, y0, x1, y1 = box
    cx, cy, r = (x0 + x1) / 2, (y0 + y1) / 2, max(x1 - x0, y1 - y0) / 2
    return (cx - r, cy - r), (cx + r, cy + r)


def ramp(attr, box, light, deep, indent="    "):
    (sx, sy), (ex, ey) = lit(box)
    return (
        f'{indent}<aapt:attr name="android:{attr}">\n'
        f'{indent}    <gradient android:type="linear" android:startX="{f(sx)}" android:startY="{f(sy)}" '
        f'android:endX="{f(ex)}" android:endY="{f(ey)}">\n'
        f'{indent}        <item android:offset="0" android:color="#FF{light}"/>\n'
        f'{indent}        <item android:offset="1" android:color="#FF{deep}"/>\n'
        f"{indent}    </gradient>\n{indent}</aapt:attr>\n"
    )


def shaded(d, box, light, deep, even_odd=False):
    """A shape lit from the upper left."""
    rule = ' android:fillType="evenOdd"' if even_odd else ""
    return f'<path android:pathData="{d}"{rule}>\n{ramp("fillColor", box, light, deep)}</path>\n'


def ink(d, even_odd=False):
    rule = ' android:fillType="evenOdd"' if even_odd else ""
    return f'<path android:pathData="{d}" android:fillColor="#FFFFFFFF"{rule}/>\n'


def vector(body, size=108, viewport=108, aapt=True):
    ns = '\n    xmlns:aapt="http://schemas.android.com/aapt"' if aapt else ""
    return (
        f'<vector xmlns:android="http://schemas.android.com/apk/res/android"{ns}\n'
        f'    android:width="{size:g}dp"\n    android:height="{size:g}dp"\n'
        f'    android:viewportWidth="{viewport:g}"\n    android:viewportHeight="{viewport:g}">\n'
        f"{body}</vector>\n"
    )


def fitted(body, scale, shift):
    return (
        f'<group android:pivotX="{f(CENTRE)}" android:pivotY="{f(CENTRE)}" android:scaleX="{scale:g}" '
        f'android:scaleY="{scale:g}" android:translateX="{f(shift[0])}" android:translateY="{f(shift[1])}">\n'
        f"{body}</group>\n"
    )


def clipped(holes, body):
    """The body less each hole, every hole walked against the canvas so the nonzero rule leaves
    it out. One group per hole: nested clips intersect, while two holes that overlapped inside
    one clip would add up their windings and fill each other back in."""
    opened = "".join(f'<group>\n<clip-path android:pathData="{CANVAS} {h}"/>\n' for h in holes)
    return opened + body + "</group>\n" * len(holes)


def circle(cx, cy, r):
    """A circle walked counter-clockwise on screen: a hole inside the canvas's rectangle."""
    return f"M {f(cx - r)},{f(cy)} a {f(r)},{f(r)} 0 1,0 {f(2 * r)},0 a {f(r)},{f(r)} 0 1,0 {f(-2 * r)},0 z"


def rrect(x0, y0, x1, y1, r):
    """A rounded rectangle walked counter-clockwise on screen, as circle() is."""
    return (
        f"M {f(x1 - r)},{f(y0)} L {f(x0 + r)},{f(y0)} A {f(r)},{f(r)} 0 0,0 {f(x0)},{f(y0 + r)} "
        f"L {f(x0)},{f(y1 - r)} A {f(r)},{f(r)} 0 0,0 {f(x0 + r)},{f(y1)} "
        f"L {f(x1 - r)},{f(y1)} A {f(r)},{f(r)} 0 0,0 {f(x1)},{f(y1 - r)} "
        f"L {f(x1)},{f(y0 + r)} A {f(r)},{f(r)} 0 0,0 {f(x1 - r)},{f(y0)} Z"
    )


def grow(shape, by):
    x0, y0, x1, y1, r = shape
    return (x0 - by, y0 - by, x1 + by, y1 + by, r + by)


def folded(fold):
    """The wallet in one outline: the flap along the top, the slot [fold] wide under it, and the
    body, which stands out past the flap on the right."""
    x0, y0, x1, y1 = BODY
    flap_right, flap_corner = FLAP
    slot_left, slot_mid, _ = FOLD
    c, h = BODY_CORNER, fold / 2
    top, bottom = slot_mid - h, slot_mid + h
    return (
        f"M {f(x0 + c)},{f(y0)} L {f(flap_right - flap_corner)},{f(y0)} "
        f"A {f(flap_corner)},{f(flap_corner)} 0 0,1 {f(flap_right)},{f(y0 + flap_corner)} L {f(flap_right)},{f(top)} "
        f"L {f(slot_left)},{f(top)} A {f(h)},{f(h)} 0 0,0 {f(slot_left)},{f(bottom)} "
        f"L {f(x1 - c)},{f(bottom)} A {f(c)},{f(c)} 0 0,1 {f(x1)},{f(bottom + c)} "
        f"L {f(x1)},{f(y1 - c)} A {f(c)},{f(c)} 0 0,1 {f(x1 - c)},{f(y1)} "
        f"L {f(x0 + c)},{f(y1)} A {f(c)},{f(c)} 0 0,1 {f(x0)},{f(y1 - c)} "
        f"L {f(x0)},{f(y0 + c)} A {f(c)},{f(c)} 0 0,1 {f(x0 + c)},{f(y0)} Z"
    )


def wallet(colour, gap=GAP, button=BUTTON[2], fold=FOLD[2]):
    """The wallet, less the band round the clasp; the clasp with its button cut through."""
    body_d = folded(fold)
    clasp = f"{rrect(*CLASP)} {circle(BUTTON[0], BUTTON[1], button)}"
    around = [rrect(*grow(CLASP, gap))]
    if colour:
        return clipped(around, shaded(body_d, BODY, WHITE[0], WHITE[2])) + shaded(
            clasp, CLASP[:4], SUN[0], SUN[1], even_odd=True
        )
    return clipped(around, ink(body_d)) + ink(clasp, even_odd=True)


def ground(d="M 0,0 H 108 V 108 H 0 Z"):
    return shaded(d, GROUND_LIGHT_BOX, BAY[0], BAY[2])


def background():
    what = "The badge's ground: Baia, the app's turquoise in a deeper tone, lit from the upper left."
    return HEADER.format(what=what) + vector(ground())


def foreground():
    what = (
        "The mark: a white wallet, folded over at the top, and its amber clasp; inside\n"
        f"     {KEYLINE:g} units of the centre, the keyline."
    )
    return HEADER.format(what=what) + vector(fitted(wallet(True), FIT_SCALE, FIT_SHIFT))


def monochrome():
    what = (
        "The themed icon (Android 13+): the system reads only the alpha, so the fold is cut out\n"
        "     of the wallet, and the band of the ground keeps the clasp apart from it."
    )
    return HEADER.format(what=what) + vector(fitted(wallet(False), FIT_SCALE, FIT_SHIFT), aapt=False)


def status_bar():
    # Centred by its box: the wallet's height, and from its left to the clasp's right.
    x0, x1 = BODY[0], CLASP[2]
    y0, y1 = BODY[1], BODY[3]
    mid_x = CENTRE + STAT_SCALE * ((x0 + x1) / 2 - CENTRE)
    mid_y = CENTRE + STAT_SCALE * ((y0 + y1) / 2 - CENTRE)
    shift = (12 - mid_x, 12 - mid_y)
    body = wallet(False, gap=STAT_GAP, button=STAT_BUTTON, fold=STAT_FOLD)
    what = (
        "Status-bar icon of every notification: the mark's wallet in one ink, inside 2 units of\n"
        "     air on the 24-unit grid. White on transparent, as status-bar icons must be:\n"
        "     the system tints it."
    )
    return HEADER.format(what=what) + vector(fitted(body, STAT_SCALE, shift), size=24, viewport=24, aapt=False)


def app_mark():
    disc = circle(CENTRE, CENTRE, 36.0)
    body = (
        f'<group>\n<clip-path android:pathData="{disc}"/>\n{ground()}</group>\n'
        + fitted(wallet(True), FIT_SCALE, FIT_SHIFT)
    )
    what = (
        "The launcher icon in a round mask, as one vector: the ground on a disc of the 72 that\n"
        "     show, the mark on it. The widgets draw it as a picture: their \"open Saldo\" button and\n"
        "     their setup card."
    )
    return HEADER.format(what=what) + vector(body)


def shortcut_foreground(what, paths, middle):
    s = SHORTCUT_GLYPH_SCALE
    glyph = "".join(ink(d) for d in paths)
    body = (
        f'<group android:pivotX="{f(middle[0])}" android:pivotY="{f(middle[1])}" android:scaleX="{s:g}" '
        f'android:scaleY="{s:g}" android:translateX="{f(CENTRE - middle[0])}" '
        f'android:translateY="{f(CENTRE - middle[1])}">\n{glyph}</group>\n'
    )
    note = f"A launcher shortcut's glyph in white, the foreground of its adaptive icon:\n     {what}."
    return HEADER.format(what=note) + vector(body, aapt=False)


def shortcut(name):
    """The adaptive icon: the launcher icon's ground, the glyph over it, and the glyph again as
    the themed layer, which the system reads by its alpha."""
    glyph = name.replace(".xml", "_foreground")
    note = (
        "A launcher shortcut's mark: the launcher icon's ground and a white glyph, as an adaptive\n"
        "     icon, so the launcher gives it the shape it gives every icon."
    )
    return HEADER.format(what=note) + (
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <background android:drawable="@drawable/ic_launcher_background" />\n'
        f'    <foreground android:drawable="@drawable/{glyph}" />\n'
        f'    <monochrome android:drawable="@drawable/{glyph}" />\n'
        "</adaptive-icon>\n"
    )


def main():
    outputs = [
        (RES / "ic_launcher_background.xml", background()),
        (RES / "ic_launcher_foreground.xml", foreground()),
        (RES / "ic_launcher_monochrome.xml", monochrome()),
        (RES / "ic_stat_saldo.xml", status_bar()),
        (RES / "ic_app_mark.xml", app_mark()),
    ]
    for name, spec in SHORTCUTS.items():
        outputs.append((RES / name.replace(".xml", "_foreground.xml"), shortcut_foreground(*spec)))
        outputs.append((RES / name, shortcut(name)))
    for path, text in outputs:
        path.write_text(text, encoding="utf-8", newline="\n")
        print("wrote", path.relative_to(ROOT))


if __name__ == "__main__":
    main()
