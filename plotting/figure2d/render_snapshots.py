"""Render Figure 2D snapshots as separate unlabeled five-layer image stacks.

Panel order matches the original Figure 2D: Tumor, Virtual CT, Glucose,
Epithelium, Endothelium.
"""
from pathlib import Path
import csv
import sys
import shutil

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np

ROOT = Path(__file__).resolve().parents[2]
SLICE_Z = 14
INPUT = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "resultsData/figure2D_fixed_1_1"
if not INPUT.is_absolute():
    INPUT = ROOT / INPUT
OUTPUT = ROOT / "plots/figure2D"


def render(path):
    with path.open(newline="") as stream:
        rows = [r for r in csv.DictReader(stream) if int(r["z"]) == SLICE_Z]
    if not rows:
        raise ValueError(f"No z={SLICE_Z} slice in {path}")
    width = max(int(r["x"]) for r in rows) + 1
    height = max(int(r["y"]) for r in rows) + 1
    values = np.zeros((4, height, width))
    for r in rows:
        x, y = int(r["x"]), int(r["y"])
        values[:, y, x] = [float(r[k]) for k in
                           ("glucose", "epithelial_cells", "endothelial_cells", "tumor_cells")]
    glucose, epi, endo, tumor = values
    density = np.clip((epi + endo + tumor) / 1_000_000, 0, 1)
    panels = [
        (np.ma.masked_where(tumor == 0, tumor / 1_000_000), "viridis"),
        (density, "gray"),
        (np.clip((glucose - 0.30) / 0.40, 0, 1), "viridis"),
        (np.ma.masked_where(epi == 0, epi / 1_000_000), "viridis"),
        (np.ma.masked_where(endo == 0, endo / 100_000), "viridis"),
    ]
    fig = plt.figure(figsize=(width / 8, 5 * height / 8))
    for k, (data, color) in enumerate(panels):
        ax = fig.add_axes([0, (4 - k) / 5, 1, 1 / 5])
        cm = plt.get_cmap(color).copy()
        cm.set_bad("black")
        ax.imshow(data, origin="lower", cmap=cm, vmin=0, vmax=1,
                  interpolation="nearest", aspect="equal")
        ax.set_axis_off()
    destination = OUTPUT / f"{path.stem}_z{SLICE_Z}.png"
    fig.savefig(destination, dpi=160, pad_inches=0)
    plt.close(fig)
    print(f"Rendered {destination}")


def main():
    files = sorted(INPUT.glob("day_*.csv"))
    if not files:
        raise FileNotFoundError(f"No numerical snapshots in {INPUT}")
    if OUTPUT.exists():
        shutil.rmtree(OUTPUT)
    OUTPUT.mkdir(parents=True)
    for path in files:
        render(path)


if __name__ == "__main__":
    main()
