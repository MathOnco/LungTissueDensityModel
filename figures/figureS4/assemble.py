"""Assemble S4 from pre-sized PNG panels without resampling."""
import argparse
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
from layout import DPI, WIDTH, PAD, ROW_H, GAP, LETTER_GUTTER, TOP_MARGIN, placements, panel_pixels

ROOT = Path(__file__).resolve().parents[2]
import sys
sys.path.insert(0, str(ROOT))
from figures.style import helvetica_pillow
SOURCE = ROOT / "plots" / "supplementary"
OUT = Path(__file__).resolve().parent

def font(px):
    return helvetica_pillow(px)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--pdf', action='store_true')
    args = parser.parse_args()
    height = 2 * PAD + 3 * ROW_H + 2 * GAP
    canvas = Image.new("RGB", (WIDTH, height), "white")
    draw = ImageDraw.Draw(canvas)
    label_font = font(round(12 * DPI / 72))
    for letter, (x, y, w, h) in placements().items():
        path = SOURCE / f"figureS4{letter}.png"
        if not path.is_file():
            raise FileNotFoundError(path)
        with Image.open(path) as source:
            panel = source.convert("RGB")
        expected = panel_pixels(letter)
        if panel.size != expected:
            raise ValueError(f"S4{letter}: got {panel.size}, expected {expected}; regenerate panels first")
        canvas.paste(panel, (x + LETTER_GUTTER, y + TOP_MARGIN))
        draw.text((x + 3, y + 3), letter, font=label_font, fill="black")
    OUT.mkdir(parents=True, exist_ok=True)
    if args.pdf:
        import pymupdf as fitz
        scale = 72 / DPI
        with fitz.open() as doc:
            page = doc.new_page(width=WIDTH * scale, height=height * scale)
            for letter, (x, y, w, h) in placements().items():
                pw, ph = panel_pixels(letter)
                left, top = x + LETTER_GUTTER, y + TOP_MARGIN
                with fitz.open(SOURCE / f"figureS4{letter}.pdf") as src:
                    page.show_pdf_page(fitz.Rect(left * scale, top * scale, (left + pw) * scale, (top + ph) * scale), src, 0)
                page.insert_text(((x + 3) * scale, (y + 3) * scale + 12), letter, fontsize=12, fontname="helv")
            doc.save(OUT / "figureS4.pdf")
    candidates = [OUT / "figureS4.png"]
    candidates.extend(OUT / f"figureS4_preview_{i:03d}.png" for i in range(1, 1000))
    for path in candidates:
        if path != candidates[0] and path.exists():
            continue
        try:
            canvas.save(path, dpi=(DPI, DPI))
            break
        except OSError:
            if path == candidates[0] and path.exists():
                continue
            raise
    else:
        raise OSError("No available preview filename")
    print(f"Wrote {path} ({WIDTH}x{height}); no panel resampling")

if __name__ == "__main__":
    main()
