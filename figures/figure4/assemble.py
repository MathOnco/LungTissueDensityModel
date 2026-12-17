"""Assemble Figure 4 from replicate 01 (A) and existing B/C plots.

Source panels are pasted at native pixel size without resampling.
"""
import argparse
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
import numpy as np
from matplotlib import font_manager

ROOT = Path(__file__).resolve().parents[2]
import sys
sys.path.insert(0, str(ROOT))
from figures.style import helvetica_pillow
HERE = Path(__file__).resolve().parent
B = ROOT / "plots/figure4BC_seed1000_interval100/figure4b.png"
C = ROOT / "plots/figure4BC_seed1000_interval100/figure4c.png"
OUT = HERE / "figure4.png"
DPI = 200
GAP = 16
MARGIN = 0
PANEL_LABEL_PT = 12


def font(size):
    return helvetica_pillow(size)


def compact_panel_a(image):
    """Trim excess blank space between panel A's headings and CT slices."""
    pixels = np.asarray(image)
    # Ignore isolated antialiased pixels and scan only the upper half.
    occupied = np.count_nonzero(np.any(pixels < 245, axis=2), axis=1) > image.width * 0.005
    rows = np.flatnonzero(occupied[:image.height // 2])
    gaps = [(int(left), int(right)) for left, right in zip(rows[:-1], rows[1:])
            if right - left > 65]
    if not gaps:
        return image
    left, right = max(gaps, key=lambda pair: pair[1] - pair[0])
    # Retain 36 px of whitespace, centered between headings and slices.
    remove = right - left - 36
    if remove <= 0:
        return image
    cut_start = left + 18
    top = image.crop((0, 0, image.width, cut_start))
    bottom = image.crop((0, cut_start + remove, image.width, image.height))
    result = Image.new("RGB", (image.width, top.height + bottom.height), "white")
    result.paste(top, (0, 0))
    result.paste(bottom, (0, top.height))
    return result


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--panel-a", type=Path, default=ROOT / "plots/figure4A_seed1000/rep01.png", help="Figure 4A image (default: replicate 01)")
    parser.add_argument('--pdf', action='store_true')
    args = parser.parse_args()
    for path in (B, C):
        if not path.is_file():
            raise FileNotFoundError(f"Missing panel: {path}. Run plotting/figure4bc/render_figure4bc.py")
    with Image.open(B) as b_img, Image.open(C) as c_img:
        b, c = b_img.convert("RGB"), c_img.convert("RGB")
    if not args.panel_a.is_file():
        raise FileNotFoundError(f"Missing Figure 4A: {args.panel_a}")
    with Image.open(args.panel_a) as image:
        a = compact_panel_a(image.convert("RGB"))
        # Remove the unused top margin while retaining the A label and legend.
        a = a.crop((0, 80, a.width, a.height))
        # Move all of panel A upward another 25 px, but keep its "A"
        # letter at exactly the previous position.
        label_patch = a.crop((0, 0, 110, 90))
        a = a.crop((0, 25, a.width, a.height))
        a.paste(label_patch, (0, 0))
    a_height = a.height
    bottom_height = max(b.height, c.height)
    bc_width = b.width + GAP + c.width
    width = round(6.5 * DPI)
    if a.width != width or bc_width > width:
        raise ValueError(f'Expected A width {width} and B/C width <= {width}; got {a.width}, {bc_width}')
    canvas = Image.new("RGB", (width, MARGIN + a_height + GAP + bottom_height + MARGIN), "white")
    a_left = (width - a.width) // 2
    canvas.paste(a, (a_left, MARGIN))
    y = MARGIN + a_height + GAP
    # Align the lower row by its visible left-side labels, rather than by
    # the full PNG canvas (which contains different internal margins).
    bc_left = (width - bc_width) // 2
    canvas.paste(b, (bc_left, y))
    canvas.paste(c, (bc_left + b.width + GAP, y))
    draw = ImageDraw.Draw(canvas)
    draw.text((bc_left + 12, y + 10), "B", fill="black", font=font(round(PANEL_LABEL_PT * DPI / 72)))
    draw.text((bc_left + b.width + GAP + 12, y + 10), "C", fill="black", font=font(round(PANEL_LABEL_PT * DPI / 72)))
    if args.pdf:
        import pymupdf as fitz
        from io import BytesIO
        scale = 72 / DPI
        with fitz.open() as doc:
            page = doc.new_page(width=canvas.width * scale, height=canvas.height * scale)
            buf = BytesIO()
            a.save(buf, format="PNG")
            page.insert_image(fitz.Rect(a_left * scale, MARGIN * scale, (a_left + a.width) * scale, (MARGIN + a.height) * scale), stream=buf.getvalue())
            for letter, source, panel, x in (("B", B, b, bc_left), ("C", C, c, bc_left + b.width + GAP)):
                with fitz.open(source.with_suffix(".pdf")) as src:
                    page.show_pdf_page(fitz.Rect(x * scale, y * scale, (x + panel.width) * scale, (y + panel.height) * scale), src, 0)
                page.insert_text(((x + 12) * scale, (y + 10) * scale + PANEL_LABEL_PT), letter, fontsize=PANEL_LABEL_PT, fontname="helv")
            doc.save(OUT.with_suffix(".pdf"))
    canvas.save(OUT, dpi=(DPI, DPI))
    print(f"Saved {OUT} ({canvas.width} x {canvas.height}); panel images were not resized")


if __name__ == "__main__":
    main()
