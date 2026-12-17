"""Shared pixel-exact Figure 6 panel sizes at the final assembly DPI."""
DPI = 200
WIDTH = 1300
PAD = 30
GAP = 22
TOP_H = 650
BOTTOM_H = 400
BOTTOM_GAP = 26
LETTER_GUTTER = 30
TOP_MARGIN = 12

def placements():
    # Narrow and shift A right, reallocating its former width to B-E.
    a_x, a_w = 70, 270
    right_x = a_x + a_w + GAP
    right_w = WIDTH - PAD - right_x
    top_col = (right_w - GAP) // 2
    bottom_col = (WIDTH - 2 * PAD - GAP) // 2
    top_row = (TOP_H - GAP) // 2
    x0 = a_x
    x1 = right_x
    x2 = x1 + top_col + GAP
    y0 = PAD + TOP_H + BOTTOM_GAP
    return {
        "A": (x0, PAD, a_w, TOP_H),
        "B": (x1, PAD, top_col, top_row),
        "C": (x2, PAD, WIDTH - PAD - x2, top_row),
        "D": (x1, PAD + top_row + GAP, top_col, top_row),
        "E": (x2, PAD + top_row + GAP, WIDTH - PAD - x2, top_row),
        "F": (PAD, y0, bottom_col, BOTTOM_H),
        "G": (PAD + bottom_col + GAP, y0, bottom_col, BOTTOM_H),
        "H": (PAD, y0 + BOTTOM_H + GAP, bottom_col, BOTTOM_H),
        "I": (PAD + bottom_col + GAP, y0 + BOTTOM_H + GAP, bottom_col, BOTTOM_H),
    }

def panel_pixels(letter):
    _, _, w, h = placements()[letter]
    return (w - LETTER_GUTTER, h - TOP_MARGIN)

def panel_inches(letter):
    w, h = panel_pixels(letter)
    return (w / DPI, h / DPI)
