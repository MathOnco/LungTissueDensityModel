"""Combine Figure 3 panels at their native 180-dpi pixel resolution.

No image scaling is performed: 10-pt labels therefore have the same
rendered size in A, B, and C. Run after regenerating both source PNGs.
"""
import argparse
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
HERE = Path(__file__).resolve().parent
PANEL_A = ROOT / "plots/figure3A_dt200/heatmaps.png"
PANELS_BC = ROOT / "plots/figure3BC/profiles.png"
OUTPUT = HERE / "figure3.png"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--pdf', action='store_true')
    args = parser.parse_args()
    for path in (PANEL_A, PANELS_BC):
        if not path.is_file():
            raise FileNotFoundError(f"Missing rendered panel: {path}")
    with Image.open(PANEL_A) as top_image, Image.open(PANELS_BC) as bottom_image:
        top = top_image.convert("RGB")
        bottom = bottom_image.convert("RGB")
        # Both renderers use 180 dpi. Preserve every source pixel exactly.
        width = round(6.5 * 180)
        if top.width != width or bottom.width != width:
            raise ValueError(f"Expected {width}px-wide panels, got {top.width}px and {bottom.width}px")
        gap = 0
        result = Image.new("RGB", (width, top.height + gap + bottom.height), "white")
        result.paste(top, ((width - top.width) // 2, 0))
        result.paste(bottom, ((width - bottom.width) // 2, top.height + gap))
        result.save(OUTPUT, dpi=(180, 180))
    if args.pdf:
        import pymupdf as fitz
        scale = 72 / 180
        with fitz.open() as doc:
            page = doc.new_page(width=width * scale, height=result.height * scale)
            for source, panel, y in ((PANEL_A, top, 0), (PANELS_BC, bottom, top.height + gap)):
                with fitz.open(source.with_suffix(".pdf")) as src:
                    page.show_pdf_page(fitz.Rect(0, y * scale, width * scale, (y + panel.height) * scale), src, 0)
            doc.save(OUTPUT.with_suffix(".pdf"))
    print(f"Saved {OUTPUT}")


if __name__ == "__main__":
    main()
