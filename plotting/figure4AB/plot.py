#!/usr/bin/env python3
"""Reproduce the original Figure 4A spatial layout from saved 3D arrays.

Each replicate is a 3-row by 6-column montage: virtual CT, glycolysis,
angiogenesis; three Z slices for each of two initial tissue densities.
Run: python plotting/figure4AB/plot.py
Output: plots/figure4A/repXX.png
"""
from pathlib import Path

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib.colors import Normalize
from matplotlib.cm import ScalarMappable
import numpy as np

ROOT = Path(__file__).resolve().parents[2]
import sys
sys.path.insert(0, str(ROOT))
from figures.style import use_helvetica
use_helvetica()
OUT = ROOT / "plots" / "figure4A_seed1000"
LAYERS = (7, 14, 21)  # original figure's layer labels (1-indexed)
OUT.mkdir(parents=True, exist_ok=True)

def read_spatial(di, mi, rep):
    path = ROOT / "resultsData" / "figure4BC_seed1000" / f"{di}_{mi}_{rep:02d}" / "spatial.npz"
    with np.load(path) as data:
        return {k: data[k].copy() for k in
                ("total_population", "mean_glycolysis", "mean_angiogenesis")}

def plot_pair(rep):
    try:
        datasets = [read_spatial(di, 1, rep) for di in (0, 4)]
    except FileNotFoundError:
        raise

    # A common density scale makes the low/high density comparison meaningful.
    density_max = max(float(d["total_population"].max()) for d in datasets)
    # Place square image axes edge-to-edge. Subplot spacing alone is insufficient:
    # imshow's equal aspect otherwise leaves gaps inside wide subplot slots.
    fig = plt.figure(figsize=(6.5, 4))
    axes = np.empty((3, 6), dtype=object)
    tile_width = 0.13
    tile_height = tile_width * 6.5 / 4
    left, bottom = 0.12, 0.045
    group_gap = 0.018
    for row in range(3):
        for col in range(6):
            axes[row, col] = fig.add_axes([
                left + col * tile_width + (group_gap if col >= 3 else 0),
                bottom + (2 - row) * tile_height,
                tile_width, tile_height,
            ])
    phenotype_cmap = plt.get_cmap("viridis").copy()
    phenotype_cmap.set_bad("black")

    for group, (panel, data) in enumerate(zip("AB", datasets)):
        for col, layer in enumerate(LAYERS):
            j = group * 3 + col
            z = layer - 1
            tissue = data["total_population"][:, :, z].astype(float)
            glycolysis = data["mean_glycolysis"][:, :, z]
            angiogenesis = data["mean_angiogenesis"][:, :, z]
            for row, values in enumerate((tissue, glycolysis, angiogenesis)):
                ax = axes[row, j]
                if row == 0:
                    ax.imshow(values.T, origin="lower", cmap="gray",
                              vmin=0, vmax=density_max, interpolation="nearest")
                else:
                    ax.imshow(np.ma.masked_invalid(values.T), origin="lower",
                              cmap=phenotype_cmap, vmin=0, vmax=4,
                              interpolation="nearest")
                    ax.set_facecolor("black")
                ax.set_axis_off()
            axes[0, j].set_title(f"Layer {layer}", fontsize=8, pad=7)

    for row, label in enumerate(("Virtual CT", "Glycolysis\nPhenotype",
                                 "Angiogenic\nPhenotype")):
        pos = axes[row, 0].get_position()
        fig.text(0.107, (pos.y0 + pos.y1) / 2, label,
                 ha="right", va="center", fontsize=8)

    # Single heading row: density labels flank the shared phenotype colorbar.
    # Keep the colorbar's title and tick labels clear of the adjacent headings.
    # Center headings over each three-layer montage; center the legend
    # on the midpoint between the two montage centers.
    low_center = left + 1.5 * tile_width
    high_center = left + 4.5 * tile_width + group_gap
    midpoint = (low_center + high_center) / 2
    fig.text(low_center, 0.770, "Low Density Normal Tissue",
             ha="center", va="center", fontsize=8)
    fig.text(high_center, 0.770, "High Density Normal Tissue",
             ha="center", va="center", fontsize=8)

    bar_width = 0.15
    cbax = fig.add_axes([midpoint - bar_width / 2, 0.785, bar_width, 0.020])
    cb = fig.colorbar(ScalarMappable(norm=Normalize(0, 4),
                                    cmap=phenotype_cmap), cax=cbax,
                      orientation="horizontal")
    cb.set_ticks([0, 4])
    cb.ax.tick_params(labelsize=8, pad=1)
    fig.text(midpoint, 0.815, "Average Phenotype",
             ha="center", va="bottom", fontsize=8)
    fig.text(0.04, 0.84, "A", fontsize=12)
    target = OUT / f"rep{rep:02d}.png"
    fig.savefig(target, dpi=200, facecolor="white")
    plt.close(fig)
    print(target.relative_to(ROOT))

def plot_single(di, mi, rep):
    data = read_spatial(di, mi, rep)
    fig, axes = plt.subplots(3, 3, figsize=(4.5, 4.5))
    cmap = plt.get_cmap("viridis").copy()
    cmap.set_bad("black")
    for col, layer in enumerate(LAYERS):
        for row, key in enumerate(("total_population", "mean_glycolysis", "mean_angiogenesis")):
            values = data[key][:, :, layer-1].T
            axes[row, col].imshow(np.ma.masked_invalid(values), origin="lower",
                                  cmap="gray" if row == 0 else cmap,
                                  vmin=0, vmax=1000000 if row == 0 else 4,
                                  interpolation="nearest")
            axes[row, col].set_xticks([])
            axes[row, col].set_yticks([])
        axes[0, col].set_title(f"Layer {layer}", fontsize=8)
    for row, label in enumerate(("Virtual CT", "Glycolysis", "Angiogenesis")):
        axes[row, 0].set_ylabel(label, fontsize=8)
    fig.suptitle(f"Density {0.1+di*0.2:.1f}, mutation {(0.001,0.01,0.1)[mi]}, rep {rep:02d}", fontsize=9)
    fig.tight_layout()
    folder = OUT / "individual"
    folder.mkdir(exist_ok=True)
    fig.savefig(folder / f"{di}_{mi}_{rep:02d}.png", dpi=200)
    plt.close(fig)

def main():
    for di in range(5):
        for mi in range(3):
            for rep in range(1, 11):
                plot_single(di, mi, rep)
    for rep in range(1, 11):
        plot_pair(rep)

if __name__ == "__main__":
    main()
