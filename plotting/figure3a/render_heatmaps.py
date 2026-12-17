"""Render Figure 3A six-panel heatmap from the completed numerical sweep."""
import csv
import sys
from pathlib import Path

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt

# Preserve the original open-axis style on quantitative panels.
plt.rcParams.update({"axes.spines.top": False, "axes.spines.right": False})
from matplotlib.patches import Rectangle
import numpy as np
import seaborn as sns

ROOT = Path(__file__).resolve().parents[2]
import sys
sys.path.insert(0, str(ROOT))
from figures.style import use_helvetica
use_helvetica()
INPUT = ROOT / "resultsData/figure3A_dt200/heatmap_replicates.csv"
OUTPUT = ROOT / "plots/figure3A_dt200"
sys.path.insert(0, str(ROOT))
from figures.style import BLUE_HIGHLIGHT, GREEN_HIGHLIGHT

FONT_SIZE = 8
PANEL_LABEL_SIZE = 12


def main():
    with INPUT.open(newline="") as handle:
        rows = list(csv.DictReader(handle))
    densities = [0.1, 0.2, 0.3, 0.5, 0.7, 0.9]
    if len(rows) != 1500:
        raise ValueError(f"Expected 1500 replicates; got {len(rows)}")
    matrices = {}
    seen = set()
    for density in densities:
        matrix = np.full((5, 5), np.nan)
        for a in range(5):
            for c in range(5):
                group = [row for row in rows
                         if abs(float(row["normal_density"]) - density) < 1e-8
                         and int(row["angiogenesis_pheno"]) == a
                         and int(row["consumption_pheno"]) == c]
                replicates = [int(row["replicate"]) for row in group]
                if sorted(replicates) != list(range(1, 11)):
                    raise ValueError(f"Incomplete or duplicate replicates for {(density, a, c)}")
                reached = [int(row["days"]) for row in group
                           if row["reached_target"].lower() == "true"]
                # Unreached runs are right-censored; never interpret their cutoff as
                # a measured time-to-target or silently average only successful runs.
                if len(reached) == 10:
                    matrix[a, c] = float(np.mean(reached))
        matrices[density] = matrix
    OUTPUT.mkdir(parents=True, exist_ok=True)
    # Match the published Figure 3A: each density has its own color scale
    # and its own slim colorbar, rather than a global scale.
    cmap = sns.color_palette("rocket", as_cmap=True).copy()
    cmap.set_bad("#bcbcbc")  # Target not reached by cutoff.
    fig, axes = plt.subplots(2, 3, figsize=(6.5, 3.85))
    fig.subplots_adjust(left=0.055, right=0.915, top=0.94, bottom=0.075,
                        wspace=0.55, hspace=0.08)
    for i, (ax, density) in enumerate(zip(axes.flat, densities)):
        data = matrices[density]
        finite = data[np.isfinite(data)]
        if not finite.size:
            ax.text(0.5, 0.5, "No runs reached target", ha="center",
                    va="center", transform=ax.transAxes, fontsize=FONT_SIZE)
            vmax = 1.0
        else:
            vmax = float(finite.max())
        image = ax.imshow(data, origin="lower", cmap=cmap, vmin=0, vmax=vmax,
                          interpolation="nearest", aspect="equal")
        # Highlight the two phenotype-density conditions expanded in panels B/C.
        highlights = {0.1: (0, 1, BLUE_HIGHLIGHT), 0.9: (1, 0, GREEN_HIGHLIGHT)}
        if density in highlights:
            consumption, angiogenesis, color = highlights[density]
            ax.add_patch(Rectangle(
                (consumption - 0.5, angiogenesis - 0.5), 1, 1,
                fill=False, edgecolor=color, linewidth=3.0, zorder=5
            ))
        ax.set_title(f"Normal Density = {density:.1f}", fontsize=FONT_SIZE, pad=5)
        ax.set_xticks(range(5))
        ax.set_yticks(range(5))
        ax.tick_params(labelsize=FONT_SIZE, length=3)
        if i >= 3:
            ax.set_xlabel("Consumption Pheno", fontsize=FONT_SIZE)
        else:
            ax.tick_params(labelbottom=False)
        if i % 3 == 0:
            ax.set_ylabel("Angiogenesis Pheno", fontsize=FONT_SIZE)
        else:
            ax.tick_params(labelleft=False)
        colorbar = fig.colorbar(image, ax=ax, fraction=0.045, pad=0.035)
        colorbar.ax.tick_params(labelsize=FONT_SIZE, length=2)
        colorbar.set_label("Mean days to 3 cm", fontsize=FONT_SIZE)
    fig.text(0.025, 0.955, "A", fontsize=PANEL_LABEL_SIZE)

    fig.savefig(OUTPUT / "heatmaps.png", dpi=180)

    fig.savefig(OUTPUT / "heatmaps.pdf", dpi=180)
    plt.close(fig)
    print(f"Saved {OUTPUT / 'heatmaps.png'}")


if __name__ == "__main__":
    main()
