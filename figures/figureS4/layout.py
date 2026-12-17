"""Pixel-exact seven-panel Supplementary Figure S4 layout."""
DPI = 200
WIDTH = 1300
PAD = 30
GAP = 22
LETTER_GUTTER = 30
TOP_MARGIN = 12
ROW_H = 410

def placements():
    top_w = (WIDTH - 2 * PAD - GAP) // 2
    bottom_w = (WIDTH - 2 * PAD - 2 * GAP) // 3
    return {
        "A": (PAD, PAD, top_w, ROW_H),
        "B": (PAD + top_w + GAP, PAD, top_w, ROW_H),
        "C": (PAD, PAD + ROW_H + GAP, top_w, ROW_H),
        "D": (PAD + top_w + GAP, PAD + ROW_H + GAP, top_w, ROW_H),
        "E": (PAD, PAD + 2 * (ROW_H + GAP), bottom_w, ROW_H),
        "F": (PAD + bottom_w + GAP, PAD + 2 * (ROW_H + GAP), bottom_w, ROW_H),
        "G": (PAD + 2 * (bottom_w + GAP), PAD + 2 * (ROW_H + GAP), WIDTH - PAD - (PAD + 2 * (bottom_w + GAP)), ROW_H),
    }

def panel_pixels(letter):
    _, _, w, h = placements()[letter]
    return w - LETTER_GUTTER, h - TOP_MARGIN

def panel_inches(letter):
    w, h = panel_pixels(letter)
    return w / DPI, h / DPI
