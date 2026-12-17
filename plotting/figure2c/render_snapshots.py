"""Render each Figure 2C snapshot as a separate, unlabeled four-image stack.

The virtual CT panel represents evolving simulated tissue density, not static input HU.
Run directly in VS Code to re-render existing snapshots without rerunning Java.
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
INPUT = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "resultsData" / "figure2C"
if not INPUT.is_absolute():
    INPUT = ROOT / INPUT
OUTPUT = ROOT / "plots" / "figure2C"

VOXEL_CAPACITY = 1_000_000
ENDO_CAPACITY = 100_000


def load(path):
    with path.open(newline="") as stream:
        rows = [row for row in csv.DictReader(stream) if int(row["z"]) == SLICE_Z]
    if not rows:
        raise ValueError(f"No data for z={SLICE_Z} in {path}")
    width = max(int(row["x"]) for row in rows) + 1
    height = max(int(row["y"]) for row in rows) + 1
    fields = np.zeros((3, height, width), dtype=float)
    for row in rows:
        x, y = int(row["x"]), int(row["y"])
        fields[:, y, x] = [float(row[k]) for k in
                           ("glucose", "epithelial_cells", "endothelial_cells")]
    return fields


def render(path):
    glucose, epithelial, endothelial = load(path)
    # Simulated tissue occupancy changes as the wound heals. Input HU is static
    # and is deliberately not used as the evolving virtual CT image.
    tissue_density = np.clip((epithelial + endothelial) / VOXEL_CAPACITY, 0, 1)
    images = (
        (tissue_density, "gray"),
        (np.clip((glucose - 0.30) / 0.40, 0, 1), "viridis"),
        (np.ma.masked_where(epithelial == 0, epithelial / VOXEL_CAPACITY), "viridis"),
        (np.ma.masked_where(endothelial == 0, endothelial / ENDO_CAPACITY), "viridis"),
    )
    height, width = glucose.shape
    fig, axes = plt.subplots(4, 1, figsize=(width / 8, 4 * height / 8),
                             gridspec_kw={"hspace": 0})
    for ax, (data, color) in zip(axes, images):
        cm = plt.get_cmap(color).copy()
        cm.set_bad("black")
        ax.imshow(data, origin="lower", cmap=cm, vmin=0, vmax=1,
                  interpolation="nearest", aspect="equal")
        ax.set_axis_off()
        ax.set_position([0, (3 - list(axes).index(ax)) / 4, 1, 1 / 4])
    destination = OUTPUT / f"{path.stem}_z{SLICE_Z}.png"
    fig.savefig(destination, dpi=160, pad_inches=0)
    plt.close(fig)
    return destination


def main():
    files = sorted(INPUT.glob("day_*.csv"))
    if not files:
        raise FileNotFoundError(f"No numerical snapshots in {INPUT}")
    if OUTPUT.exists():
        shutil.rmtree(OUTPUT)
    OUTPUT.mkdir(parents=True)
    for path in files:
        print(f"Rendered {render(path)}")


if __name__ == "__main__":
    main()
