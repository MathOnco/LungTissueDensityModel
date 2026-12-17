"""Render Figure 6A-E using existing CT and sweep outputs.

From repository root:
    python plotting/figure6/plot_scores.py

No simulations are run. Requires numpy and matplotlib.
"""
import csv
import argparse
import sys
from pathlib import Path

import numpy as np
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt

# Match the original manuscript's open-axis style on quantitative plots.
plt.rcParams.update({"axes.spines.top": False, "axes.spines.right": False})
plt.rcParams.update({"font.size": 8, "axes.titlesize": 8, "axes.labelsize": 8,
                     "xtick.labelsize": 8, "ytick.labelsize": 8,
                     "legend.fontsize": 8})
import seaborn as sns
import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "figures" / "figure6"))
from layout import DPI, panel_inches

ROOT = Path(__file__).resolve().parents[2]
import sys
sys.path.insert(0, str(ROOT))
from figures.style import use_helvetica
use_helvetica()
sys.path.insert(0, str(ROOT / "experiments"))
from figure6_analysis import load_ct

DATA = ROOT / "resultsData" / "figure6_analysis"
OUT = ROOT / "plots" / "figure6"
PATIENT = ROOT / "patientData"

PANELS = {
    "B": ("angiogenesis", "glycolysis", "layer_score", "Layer score"),
    "C": ("movement_rate", "division_rate", "layer_score", "Layer score"),
    "D": ("angiogenesis", "glycolysis", "day_score", "Day score"),
    "E": ("movement_rate", "division_rate", "day_score", "Day score"),
}


def shell_mean(density, tumor):
    """Unique non-tumor voxels at Euclidean distance <=3 voxels from tumor."""
    shape = tumor.shape
    near = np.zeros(shape, dtype=bool)
    for dz in range(-3, 4):
        for dy in range(-3, 4):
            for dx in range(-3, 4):
                if dz*dz + dy*dy + dx*dx > 9:
                    continue
                offset = (dz, dy, dx)
                src, dst = [], []
                for d, n in zip(offset, shape):
                    lo, hi = max(0, -d), min(n, n-d)
                    src.append(slice(lo, hi))
                    dst.append(slice(lo+d, hi+d))
                near[tuple(dst)] |= tumor[tuple(src)]
    shell = near & ~tumor
    if not shell.any():
        raise ValueError("No surrounding normal tissue")
    return float(density[shell].mean()), int(shell.sum())


def panel_a():
    # Published scalar shell means; original CT inputs are not distributed.
    with (DATA / "figure6A_normal_density.csv").open(newline="") as f:
        records = list(csv.DictReader(f))
    vals = np.array([float(r["normal_density"]) for r in records])
    fig, ax = plt.subplots(figsize=panel_inches("A"), layout="constrained")
    ax.hist(vals, bins=np.linspace(0, max(0.35, float(vals.max())*1.05), 15),
            color="#a6cbe2", histtype="bar", rwidth=1.0)
    ax.set_xlim(0, 0.4)
    ax.set_xticks([0.0, 0.2, 0.4], ["0.0", "0.2", "0.4"])
    ax.set_xlabel("Normal tissue\ndensity")
    ax.set_ylabel("Number of scans")
    save(fig, "figure6A")
    print(f"6A: {len(records)} unique initial scans; range {vals.min():.4f}–{vals.max():.4f}; >=0.3: {(vals>=0.3).sum()}")


def save(fig, name):
    for ext in ("png", "pdf"):
        fig.savefig(OUT / f"{name}.{ext}", dpi=DPI)
    plt.close(fig)


def panel_heatmaps():
    # Recompute aggregation from the complete scored sweep, so panels cannot
    # accidentally inherit incorrect labels or groupings from earlier CSVs.
    with (DATA / "scored_sweep.csv").open(newline="") as f:
        scored = list(csv.DictReader(f))
    expected = 33750 if DATA.name.endswith("_extended") else 28125
    if len(scored) != expected:
        raise ValueError(f"Expected {expected} simulations, found {len(scored)}")
    for panel, (x, y, metric, title) in PANELS.items():
        best = {}
        for r in scored:
            key = (int(r["case_index"]), float(r[x]), float(r[y]))
            best[key] = max(best.get(key, -float("inf")), float(r[metric]))
        xs = sorted({k[1] for k in best})
        ys = sorted({k[2] for k in best})
        if len(xs) != (6 if DATA.name.endswith("_extended") and panel in ("C", "E") else 5) or len(ys) != 5:
            raise ValueError(f"Unexpected panel {panel} parameter grid")
        matrix = np.full((len(ys), len(xs)), np.nan)
        rows = []
        for j, yy in enumerate(ys):
            for i, xx in enumerate(xs):
                values = [best[(case, xx, yy)] for case in range(45)]
                matrix[j, i] = float(np.mean(values))
                rows.append({x: xx, y: yy, "mean_score": matrix[j, i], "n_cases": 45})
        with (DATA / f"figure6{panel}_verified.csv").open("w", newline="") as f:
            writer = csv.DictWriter(f, fieldnames=list(rows[0]))
            writer.writeheader()
            writer.writerows(rows)
        if panel in ("C", "E"):
            fig = plt.figure(figsize=panel_inches(panel))
            ax = fig.add_axes([0.25, 0.23, 0.48, 0.69])
            cax = fig.add_axes([0.76, 0.23, 0.025, 0.69])
        else:
            fig, ax = plt.subplots(figsize=panel_inches(panel), layout="constrained")
        im = ax.imshow(matrix, origin="lower", cmap=sns.color_palette("rocket", as_cmap=True), vmin=0, vmax=1,
                       interpolation="nearest", aspect="equal")
        ax.set_xticks(range(len(xs)), [f"{v:g}" for v in xs])
        ax.set_yticks(range(len(ys)), [f"{v:g}" for v in ys])
        ax.set_xlabel(x.replace("_", " ").title() + (" (log10)" if x.endswith("rate") else " phenotype"))
        ax.set_ylabel(y.replace("_", " ").title() + (" (log10)" if y.endswith("rate") else " phenotype"))
        if panel in ("C", "E"):
            fig.colorbar(im, cax=cax, label=title, ticks=[0, 0.5, 1])
        else:
            fig.colorbar(im, ax=ax, label=title, fraction=0.046, pad=0.035)
        save(fig, f"figure6{panel}")
        print(f"6{panel}: {title} min={matrix.min():.4f}, max={matrix.max():.4f}")


def main():
    global DATA, OUT
    parser = argparse.ArgumentParser()
    parser.add_argument("--extended", action="store_true")
    parser.add_argument("--exclude-slowest", action="store_true")
    parser.add_argument("--eq-0", action="store_true")
    parser.add_argument("--epi50", action="store_true")
    parser.add_argument("--old-endo-death", action="store_true")
    args = parser.parse_args()
    if args.old_endo_death and (args.epi50 or args.eq_0 or args.extended or args.exclude_slowest):
        parser.error("--old-endo-death cannot be combined with other variants")
    if args.epi50 and (args.eq_0 or args.extended or args.exclude_slowest):
        parser.error("--epi50 cannot be combined with other variants")
    if args.eq_0 and (args.extended or args.exclude_slowest):
        parser.error("--eq-0 cannot be combined with other variants")
    if args.extended and args.exclude_slowest:
        parser.error("Choose one of --extended or --exclude-slowest")
    if args.old_endo_death:
        DATA = ROOT / "resultsData" / "figure6_analysis_old_endo_death"
        OUT = ROOT / "plots" / "figure6_old_endo_death"
    if args.epi50:
        DATA = ROOT / "resultsData" / "figure6_analysis_epi50"
        OUT = ROOT / "plots" / "figure6_baseline_endo_epi50"
    if args.eq_0:
        DATA = ROOT / "resultsData" / "figure6_analysis_eq_0"
        OUT = ROOT / "plots" / "figure6_eq_0"
    if args.exclude_slowest:
        DATA = ROOT / "resultsData" / "figure6_analysis_no_slowest"
        OUT = ROOT / "plots" / "figure6_no_slowest"
    if args.extended:
        DATA = ROOT / "resultsData" / "figure6_analysis_extended"
        OUT = ROOT / "plots" / "figure6_extended"
    OUT.mkdir(parents=True, exist_ok=True)
    DATA.mkdir(parents=True, exist_ok=True)
    panel_a()
    panel_heatmaps()
    print(f"Figures saved to {OUT}")


if __name__ == "__main__":
    main()
