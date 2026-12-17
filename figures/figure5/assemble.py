"""Assemble Figure 5 from existing validated 5A and 5B renderings.

Figure 5B snapshots are rendered at final size and pasted without resampling.
Figure 5A is rendered at its final size, without post-render stretching.
Run from repository root: python figures/figure5/assemble.py
"""
import argparse
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
from matplotlib import font_manager

ROOT = Path(__file__).resolve().parents[2]
import sys
sys.path.insert(0, str(ROOT))
from figures.style import helvetica_pillow
OUT = Path(__file__).resolve().parent / "figure5.png"
A = ROOT / "plots/figure5A/figure5a.png"
BROOT = ROOT / "plots/figure5B_dt200/figures"
SNAPSHOTS = (
    ("0_8_early_day_012213.png", "Day 12213"),
    ("1_8_early_day_000855.png", "Day 855"),
    ("0_8_late_day_014463.png", "Day 14463"),
    ("1_8_late_day_002618.png", "Day 2618"),
)
DPI = 200
PAD = 20
GAP = 0
PANEL_GAP = 16
TARGET_WIDTH = 1300
SNAPSHOT_SIZE = 430
PANEL_A_SIZE = (340, 792)
LABEL_SIZE = round(12 * DPI / 72)
TEXT_SIZE = round(8 * DPI / 72)


def font(px):
    return helvetica_pillow(px)


def load(path):
    if not path.is_file():
        raise FileNotFoundError(f"Missing {path}; render the corresponding panel first")
    with Image.open(path) as image:
        return image.convert("RGB")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--pdf', action='store_true')
    args = parser.parse_args()
    a = load(A)
    shots = [load(BROOT / name) for name, _ in SNAPSHOTS]
    if len({im.size for im in shots}) != 1:
        raise ValueError("Figure 5B snapshots must have matching dimensions")
    sw, sh = shots[0].size
    if sw != sh:
        raise ValueError("Figure 5B snapshots must be square")
    if (sw, sh) != (SNAPSHOT_SIZE, SNAPSHOT_SIZE):
        raise ValueError(f"Figure 5B must be rendered at {SNAPSHOT_SIZE}px square; got {sw}x{sh}")
    if a.size != PANEL_A_SIZE:
        raise ValueError(f"Figure 5A must be rendered at {PANEL_A_SIZE}, got {a.size}")
    # Preserve every source pixel, as in Figure 4.
    bw = 2 * sw + GAP
    bh = 2 * sh + GAP
    header = 66
    figure_w = TARGET_WIDTH
    content_w = a.width + PANEL_GAP + bw
    if content_w > TARGET_WIDTH - 2 * PAD:
        raise ValueError("Figure 5 panels exceed the target width")
    figure_h = PAD * 2 + header + bh
    canvas = Image.new("RGB", (figure_w, figure_h), "white")
    draw = ImageDraw.Draw(canvas)
    f = font(TEXT_SIZE)
    lf = font(LABEL_SIZE)
    a_x = (TARGET_WIDTH - content_w) // 2
    b_x = a_x + a.width + PANEL_GAP
    b_y = PAD + header
    canvas.paste(a, (a_x, b_y + (bh - a.height) // 2))
    draw.text((a_x, PAD), "A", font=lf, fill="black")
    draw.text((b_x, PAD), "B", font=lf, fill="black")
    draw.text((b_x + sw // 2, PAD + 28), "High Density Start", font=f,
              anchor="mt", fill="black")
    draw.text((b_x + sw + GAP + sw // 2, PAD + 28), "Low Density Start", font=f,
              anchor="mt", fill="black")
    for i, (shot, (_, day)) in enumerate(zip(shots, SNAPSHOTS)):
        col, row = i % 2, i // 2
        x = b_x + col * (sw + GAP)
        y = b_y + row * (sh + GAP)
        canvas.paste(shot, (x, y))
        color = "#1678bc" if col == 0 else "#d26a18"
        draw.rectangle((x, y, x + sw - 1, y + sh - 1), outline=color, width=10)
        # Place labels on the image, preserving the original dark background.
        draw.text((x + sw // 2, y + 18), day, fill="white", font=f,
                  anchor="mt", stroke_width=2, stroke_fill="black")
    # Two-row legend inside the lower snapshots, avoiding overlapping labels.
    # Phenotype legend has glycolytic/angiogenic above, both phenotypes below.
    swatch = 14
    def legend_item(x, y, color, name):
        draw.rectangle((x, y, x + swatch, y + swatch), fill=color)
        draw.text((x + swatch + 6, y + swatch / 2), name,
                  font=f, fill="white", anchor="lm", stroke_width=2, stroke_fill="black")

    legend_y = b_y + bh - 49
    legend_item(b_x + 20, legend_y, "#47802b", "Normal margin")
    legend_item(b_x + 218, legend_y, "#dddddd", "Tumor margin")
    right_x = b_x + sw
    legend_item(right_x + 12, legend_y - 15, "#ff2020", "Glycolytic pheno.")
    angiogenic_label = "Angiogenic pheno."
    angiogenic_x = right_x + sw - 12 - swatch - 6 - int(draw.textlength(angiogenic_label, font=f) + 1)
    legend_item(angiogenic_x, legend_y - 15, "#2020ff", angiogenic_label)
    legend_item(right_x + 135, legend_y + 12, "#ec00d8", "Both phenotypes")
    OUT.parent.mkdir(parents=True, exist_ok=True)
    if args.pdf:
        import pymupdf as fitz
        from io import BytesIO
        scale = 72 / DPI
        ay = b_y + (bh - a.height) // 2
        with fitz.open() as doc:
            page = doc.new_page(width=figure_w * scale, height=figure_h * scale)
            # Keep the annotated snapshot region at native resolution.
            region = canvas.crop((b_x, 0, figure_w, figure_h))
            buf = BytesIO()
            region.save(buf, format="PNG")
            page.insert_image(fitz.Rect(b_x * scale, 0, figure_w * scale, figure_h * scale), stream=buf.getvalue())
            with fitz.open(A.with_suffix(".pdf")) as src:
                page.show_pdf_page(fitz.Rect(a_x * scale, ay * scale, (a_x + a.width) * scale, (ay + a.height) * scale), src, 0)
            page.insert_text((a_x * scale, PAD * scale + 12), "A", fontsize=12, fontname="helv")
            doc.save(OUT.with_suffix(".pdf"))
    canvas.save(OUT, dpi=(DPI, DPI))
    print(f"Saved {OUT} ({figure_w} x {figure_h} px); all panel images pasted without resizing")


if __name__ == "__main__":
    main()
