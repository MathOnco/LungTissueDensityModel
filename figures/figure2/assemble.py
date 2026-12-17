"""Assemble Figure 2 using the vector A/B PDF and existing C/D snapshot PNGs.

From LungTissueDensityModel repository root:
    python figures/figure2/assemble.py

Requires PyMuPDF (pip install pymupdf). The source PDF defaults to the
local figures/figure2/WoundHealingAB.pdf; use --base to override.
No simulations or snapshot renderers are rerun.
"""
from pathlib import Path
import argparse
import pymupdf as fitz
from matplotlib import colormaps

ROOT = Path(__file__).resolve().parents[2]
HERE = Path(__file__).resolve().parent
DEFAULT_BASE = HERE / "WoundHealingAB.pdf"
DEFAULT_C = (0, 300, 1200)
DEFAULT_D = (0, 300, 1200)
SLICE = 14


def parse_days(value):
    days = tuple(int(x.strip()) for x in value.split(","))
    if len(days) != 3 or any(x < 0 for x in days):
        raise argparse.ArgumentTypeError("Provide exactly three nonnegative comma-separated days")
    return days


def assemble(base, c_days, d_days, output):
    if not base.is_file():
        raise FileNotFoundError(f"Missing cleaned Figure 2 A/B PDF: {base}")
    snapshots = {}
    for panel, days in (("C", c_days), ("D", d_days)):
        for day in days:
            path = ROOT / "plots" / f"figure2{panel}" / f"day_{day:05d}_z{SLICE}.png"
            if not path.is_file():
                raise FileNotFoundError(f"Missing snapshot: {path}. Render existing CSVs first.")
            snapshots[panel, day] = path

    source = fitz.open(base)
    if len(source) != 1:
        raise ValueError("Expected a single-page A/B PDF")
    bounds = source[0].rect
    if abs(bounds.width - bounds.height) > 1:
        raise ValueError(f"Expected square A/B page, got {bounds}")
    # Preserve A/B at original size, but extend the page vertically to fit
    # square spatial slices instead of distorting five rows into a short area.
    page_height = max(bounds.height, 545)
    doc = fitz.open()
    page = doc.new_page(width=bounds.width, height=page_height)
    page.show_pdf_page(fitz.Rect(0, 0, bounds.width, bounds.height), source, 0)

    # The original PDF retains C/D letters in different vertical positions.
    # Mask the original D at the left edge of B's lower whitespace, and clear
    # everything beneath the A/B artwork. Do not cover either source image.
    page.draw_rect(fitz.Rect(278, 153, 300, 177),
                   color=None, fill=(1, 1, 1), overlay=True)
    top = 197
    page.draw_rect(fitz.Rect(0, top, bounds.width, page_height),
                   color=None, fill=(1, 1, 1), overlay=True)

    # Restore the original horizontal density scale below A and above C.
    # Use the same viridis color map as the epithelial/endothelial images.
    bar_x0, bar_x1 = 78, 194
    bar_y0, bar_y1 = 200, 208
    cmap = colormaps["viridis"]
    segments = 116
    for k in range(segments):
        rgb = cmap((k + 0.5) / segments)[:3]
        x0 = bar_x0 + (bar_x1 - bar_x0) * k / segments
        x1 = bar_x0 + (bar_x1 - bar_x0) * (k + 1) / segments
        page.draw_rect(fitz.Rect(x0, bar_y0, x1 + 0.02, bar_y1),
                       fill=rgb, color=None, overlay=True)
    page.draw_rect(fitz.Rect(bar_x0, bar_y0, bar_x1, bar_y1),
                   color=(0, 0, 0), width=0.35, overlay=True)
    page.insert_text((bar_x0 - 2, 218), "0", fontsize=10, fontname="helv")
    page.insert_text((bar_x1 - 2, 218), "1", fontsize=10, fontname="helv")
    # A direct baseline avoids PyMuPDF silently omitting text when a textbox
    # is too short for the selected font.
    label = "normalized density"
    label_size = 10
    label_width = fitz.get_text_length(label, fontname="helv", fontsize=label_size)
    page.insert_text(((bar_x0 + bar_x1 - label_width) / 2, 227),
                     label, fontsize=label_size, fontname="helv")

    # Equal-size square tiles in both panels, including all five D rows.
    tile = 67
    panel_width = 3 * tile
    positions = {"C": 34, "D": 315}
    days_by_panel = {"C": c_days, "D": d_days}
    row_labels = {
        "C": ("Virtual CT", "Glucose", "Epithelium", "Endothelium"),
        "D": ("Tumor", "Virtual CT", "Glucose", "Epithelium", "Endothelium"),
    }
    grid_top = 183
    for panel in ("C", "D"):
        x0 = positions[panel]
        panel_top = grid_top + (tile if panel == "C" else 0)
        # Keep C at its prior position; lower D slightly independently of the grids.
        letter_y = (195 + tile - 36) if panel == "C" else (195 - 36 + 16)
        page.insert_text((7 if panel == "C" else 283, letter_y),
                         panel, fontsize=16, fontname="helv")
        for i, day in enumerate(days_by_panel[panel]):
            day_rect = fitz.Rect(x0 + i * tile, panel_top - 18,
                                 x0 + (i + 1) * tile, panel_top - 1)
            page.insert_textbox(day_rect, f"Day {day}", fontsize=10,
                                fontname="helv", align=fitz.TEXT_ALIGN_CENTER)
            image = fitz.open(snapshots[panel, day])
            pix = image[0].get_pixmap(alpha=False)
            nrows = len(row_labels[panel])
            if abs(pix.height / pix.width - nrows) > 0.2:
                raise ValueError(f"Unexpected stack aspect ratio: {snapshots[panel, day]}")
            for j in range(nrows):
                clip = fitz.Rect(0, j * pix.height / nrows,
                                 pix.width, (j + 1) * pix.height / nrows)
                row_pix = image[0].get_pixmap(clip=clip, alpha=False)
                target = fitz.Rect(x0 + i * tile, panel_top + j * tile,
                                   x0 + (i + 1) * tile, panel_top + (j + 1) * tile)
                page.insert_image(target, pixmap=row_pix, keep_proportion=False)
            image.close()

    # Shared labels: C's four rows align with D's rows 2–5.
    # The extra tumor label belongs above the common sequence.
    for j, label in enumerate(row_labels["D"]):
        y = grid_top + j * tile
        label_size = 10
        label_width = fitz.get_text_length(label, fontname="helv", fontsize=label_size)
        page.insert_text(((238 + 313 - label_width) / 2, y + tile / 2 + 3.5),
                         label, fontsize=label_size, fontname="helv")
    output.parent.mkdir(parents=True, exist_ok=True)
    doc.save(output, garbage=4, deflate=True)
    preview = fitz.open(output)
    preview[0].get_pixmap(matrix=fitz.Matrix(2, 2), alpha=False).save(output.with_suffix(".png"))
    print(f"Saved {output} and {output.with_suffix('.png')}")
    preview.close()
    doc.close()
    source.close()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", type=Path, default=DEFAULT_BASE)
    parser.add_argument("--c-days", type=parse_days, default=DEFAULT_C)
    parser.add_argument("--d-days", type=parse_days, default=DEFAULT_D)
    parser.add_argument("--output", type=Path, default=HERE / "figure2.pdf")
    args = parser.parse_args()
    assemble(args.base, args.c_days, args.d_days, args.output)


if __name__ == "__main__":
    main()
