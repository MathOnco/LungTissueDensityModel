"""Assemble Figure 6 from pre-sized panel PNGs without any resampling."""
import argparse
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
from layout import DPI, WIDTH, PAD, GAP, TOP_H, BOTTOM_H, BOTTOM_GAP
from layout import LETTER_GUTTER, TOP_MARGIN, placements, panel_pixels

ROOT = Path(__file__).resolve().parents[2]
import sys
sys.path.insert(0, str(ROOT))
from figures.style import helvetica_pillow
SOURCE = ROOT / "plots" / "figure6"
OUT = Path(__file__).resolve().parent


def font(px):
    return helvetica_pillow(px)


def main():
    global SOURCE, OUT
    parser = argparse.ArgumentParser()
    parser.add_argument("--pdf", action="store_true", help="Also assemble original vector PDF panels")
    parser.add_argument("--eq-0", action="store_true")
    parser.add_argument("--epi50", action="store_true")
    parser.add_argument("--old-endo-death", action="store_true")
    args = parser.parse_args()
    if args.old_endo_death and (args.epi50 or args.eq_0):
        parser.error("--old-endo-death cannot be combined with other variants")
    if args.epi50 and args.eq_0:
        parser.error("Choose one initialization variant")
    if args.old_endo_death:
        SOURCE = ROOT / "plots" / "figure6_old_endo_death"
        OUT = OUT / "old_endo_death"
    if args.epi50:
        SOURCE = ROOT / "plots" / "figure6_baseline_endo_epi50"
        OUT = OUT / "epi50"
    if args.eq_0:
        SOURCE = ROOT / "plots" / "figure6_eq_0"
        OUT = OUT / "eq_0"
    total_h = 2 * PAD + TOP_H + BOTTOM_GAP + 2 * BOTTOM_H + GAP
    canvas = Image.new("RGB", (WIDTH, total_h), "white")
    draw = ImageDraw.Draw(canvas)
    label_font = font(round(12 * DPI / 72))
    for letter, (x, y, w, h) in placements().items():
        path = SOURCE / f"figure6{letter}.png"
        if not path.is_file():
            raise FileNotFoundError(f"Missing {path}")
        with Image.open(path) as source:
            panel = source.convert("RGB")
        expected = panel_pixels(letter)
        if panel.size != expected:
            raise ValueError(
                f"Figure 6{letter} is {panel.size}, expected {expected}. "
                "Regenerate all panels with the updated plotting scripts.")
        canvas.paste(panel, (x + LETTER_GUTTER, y + TOP_MARGIN))
        draw.text((x + 3, y + 3), letter, font=label_font, fill="black")
    OUT.mkdir(parents=True, exist_ok=True)
    if args.pdf:
        import fitz
        scale = 72 / DPI
        with fitz.open() as doc:
            page = doc.new_page(width=WIDTH * scale, height=total_h * scale)
            for letter, (x, y, w, h) in placements().items():
                panel_w, panel_h = panel_pixels(letter)
                left, top = x + LETTER_GUTTER, y + TOP_MARGIN
                rect = fitz.Rect(left * scale, top * scale, (left + panel_w) * scale, (top + panel_h) * scale)
                with fitz.open(SOURCE / f'figure6{letter}.pdf') as panel_doc:
                    if len(panel_doc) != 1:
                        raise ValueError(f'Expected one page for panel {letter}')
                    page.show_pdf_page(rect, panel_doc, 0)
                page.insert_text(((x + 3) * scale, (y + 3) * scale + 12), letter, fontsize=12, fontname='helv')
            doc.save(OUT / 'figure6.pdf')
        print(f'Wrote {OUT / "figure6.pdf"}')
    # Try the canonical path, then fresh numbered paths if Windows has an
    # earlier image open. Never overwrite an existing numbered preview.
    candidates = [OUT / "figure6.png"]
    candidates.extend(OUT / f"figure6_preview_{i:03d}.png" for i in range(1, 1000))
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
        raise OSError("No available Figure 6 preview filename")
    print(f"Wrote {path} ({WIDTH}x{total_h}), panels pasted pixel-for-pixel")


if __name__ == "__main__":
    main()
