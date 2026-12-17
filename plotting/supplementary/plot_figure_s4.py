"""Reproduce Supplementary Figure 4 from existing Figure 6 fitted parameters and CT profiles.
Run from repository root: python plotting/supplementary/plot_figure_s4.py
No model simulations. Uses numpy, matplotlib, scipy.
"""
import csv
from collections import defaultdict
from pathlib import Path
import numpy as np
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt

# Match the original manuscript's open-axis style on quantitative plots.
plt.rcParams.update({"axes.spines.top": False, "axes.spines.right": False})
from scipy.stats import mannwhitneyu
import seaborn as sns
import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[2]))
from figures.figureS4.layout import DPI, panel_inches

plt.rcParams.update({"font.size": 8, "axes.labelsize": 8, "axes.titlesize": 8,
                     "xtick.labelsize": 8, "ytick.labelsize": 8,
                     "legend.fontsize": 8, "figure.titlesize": 8})

ROOT = Path(__file__).resolve().parents[2]
import sys
sys.path.insert(0, str(ROOT))
from figures.style import use_helvetica
use_helvetica()
DATA = ROOT / "resultsData" / "figure6_analysis_old_endo_death"
OUT = ROOT / "plots" / "supplementary"
OUT.mkdir(parents=True, exist_ok=True)

def read(path):
    with path.open(newline="") as f:
        return list(csv.DictReader(f))

def save(fig, letter):
    fig.savefig(OUT / f"figureS4{letter}.png", dpi=DPI)
    fig.savefig(OUT / f"figureS4{letter}.pdf")
    plt.close(fig)

def main():
    cases = read(DATA / "publication_cases.csv")
    fits = read(DATA / "figure6_best_fits.csv")
    profiles = read(DATA / "ct_layer_profiles.csv")
    if not (len(cases) == len(fits) == len(profiles) == 45):
        raise ValueError("Expected 45 aligned case, fit and profile rows")
    for i, (fit, profile) in enumerate(zip(fits, profiles)):
        if int(fit["case_index"]) != i or int(profile["case_index"]) != i:
            raise ValueError(f"Case ordering mismatch at {i}")
    paired = defaultdict(dict)
    for i, case in enumerate(cases):
        key = case["tumor_group"]
        yr = int(case["yearSetting"])
        if yr in paired[key]:
            raise ValueError(f"Duplicate interval for {key} year {yr}")
        paired[key][yr] = i
    pairs = [(key, v[1], v[2]) for key, v in paired.items() if 1 in v and 2 in v]
    print(f"S4 A-E: {len(pairs)} paired tumors (original figure: 13)")
    if len(pairs) != 13:
        raise ValueError("Expected 13 paired tumors; inspect interval identifiers")

    columns = [("A", "angiogenesis", "Angiogenesis phenotype"),
               ("B", "glycolysis", "Glycolysis phenotype"),
               ("C", "movement_rate_log10", "log10 movement rate"),
               ("D", "division_rate_log10", "log10 division rate")]
    for letter, field, label in columns:
        x = np.array([float(fits[i][field]) for _, i, j in pairs])
        y = np.array([float(fits[j][field]) for _, i, j in pairs])
        fig, ax = plt.subplots(figsize=panel_inches(letter), layout="constrained")
        # Plot occupied parameter-grid cells at their actual grid dimensions.
        # Missing combinations remain white; repeated pairs determine cell color.
        xs = np.sort(np.unique(x))
        ys = np.sort(np.unique(y))
        xstep = np.min(np.diff(xs)) if len(xs) > 1 else 1.0
        ystep = np.min(np.diff(ys)) if len(ys) > 1 else 1.0
        if letter == "A":
            # Show the full angiogenesis phenotype domain, including state 0,
            # even when no paired tumor occupies that state.
            xstep = ystep = 1.0
            xgrid = ygrid = np.arange(0.0, 5.0, 1.0)
        else:
            xgrid = np.arange(xs[0], xs[-1] + xstep * 0.5, xstep)
            ygrid = np.arange(ys[0], ys[-1] + ystep * 0.5, ystep)
        values = np.full((len(ygrid), len(xgrid)), np.nan)
        for xi, yi in zip(x, y):
            ix = int(np.argmin(np.abs(xgrid - xi)))
            iy = int(np.argmin(np.abs(ygrid - yi)))
            values[iy, ix] = (0 if np.isnan(values[iy, ix]) else values[iy, ix]) + 1
        masked = np.ma.masked_invalid(values)
        cmap = plt.get_cmap("Blues").copy()
        cmap.set_bad("white")
        mesh = ax.pcolormesh(
            np.r_[xgrid - xstep / 2, xgrid[-1] + xstep / 2],
            np.r_[ygrid - ystep / 2, ygrid[-1] + ystep / 2],
            masked, cmap=cmap, vmin=0, vmax=max(2, int(np.nanmax(values))),
            shading="flat")
        fig.colorbar(mesh, ax=ax, label="Tumor count", fraction=0.046, pad=0.035)
        # Both years share the same parameter scale and identical axis limits.
        # Equal data-unit aspect keeps every heatmap cell square.
        common_min = min(xgrid[0] - xstep / 2, ygrid[0] - ystep / 2)
        common_max = max(xgrid[-1] + xstep / 2, ygrid[-1] + ystep / 2)
        ax.set_xlim(common_min, common_max)
        ax.set_ylim(common_min, common_max)
        ax.set_aspect("equal", adjustable="box")
        common_ticks = np.arange(0, 5) if letter == "A" else np.union1d(xgrid, ygrid)
        ax.set_xticks(common_ticks)
        ax.set_yticks(common_ticks)
        ax.set(xlabel=f"{label}, year 1", ylabel=f"{label}, year 2")
        save(fig, letter)
        print(f"S4{letter}: exact agreement {int(np.sum(x==y))}/{len(x)}")
    first = np.array([float(fits[i]["percent_volume_change"]) for _,i,j in pairs])
    second = np.array([float(fits[j]["percent_volume_change"]) for _,i,j in pairs])
    fig, ax = plt.subplots(figsize=panel_inches("E"), layout="constrained")
    ax.scatter(first, second, s=12)
    lo, hi = min(first.min(),second.min()), max(first.max(),second.max())
    ax.plot([lo,hi],[lo,hi], color="gray", lw=1)
    ax.set(xlabel="Volume change, year 1 (%)", ylabel="Volume change, year 2 (%)")
    save(fig,"E")
    print(f"S4E: Pearson r={np.corrcoef(first,second)[0,1]:.4f}")

    # Use the innermost (deepest) six-connected erosion layer as the\n    # central tumor density proxy; layer_0 is the outer boundary.
    densities = []
    for i, (case, profile) in enumerate(zip(cases,profiles)):
        n = int(profile["layer_count"])
        if n < 1:
            raise ValueError(f"Empty CT layer profile {i}")
        densities.append(float(profile[f"layer_{n - 1}"]))
    groups = []
    for case in cases:
        histology = case["type"].lower()
        if "adenocarcinoma" in histology:
            groups.append("Adeno")
        elif "squamous" in histology:
            groups.append("Squam")
        else:
            groups.append("Other")
    growth = np.array([float(f["percent_volume_change"]) for f in fits])
    fig, ax = plt.subplots(figsize=panel_inches("F"), layout="constrained")
    for group, color in [("Adeno","tab:blue"),("Squam","tab:orange"),("Other","tab:gray")]:
        ix = [i for i,g in enumerate(groups) if g==group]
        if ix:
            ax.scatter(growth[ix],np.array(densities)[ix],label=f"{group} (n={len(ix)})",
                       color=color, s=12, alpha=.85)
    ax.set(xlabel="Tumor volume change (%)",ylabel="Innermost CT tumor layer density")
    ax.legend()
    save(fig,"F")
    ad = np.array([d for d,g in zip(densities,groups) if g=="Adeno"])
    sq = np.array([d for d,g in zip(densities,groups) if g=="Squam"])
    if len(ad)<2 or len(sq)<2:
        raise ValueError("Insufficient adenocarcinoma or squamous cases")
    p = mannwhitneyu(ad,sq,alternative="two-sided").pvalue
    fig, ax = plt.subplots(figsize=panel_inches("G"),layout="constrained")
    sns.boxplot(x=["Adeno"] * len(ad) + ["Squam"] * len(sq),
                y=np.concatenate([ad, sq]), ax=ax,
                order=["Adeno", "Squam"],
                hue=["Adeno"] * len(ad) + ["Squam"] * len(sq),
                hue_order=["Adeno", "Squam"],
                palette={"Adeno": "tab:blue", "Squam": "tab:orange"},
                dodge=False, legend=False)
    values = np.concatenate([ad, sq])
    lo, hi = float(values.min()), float(values.max())
    pad = max(0.005, 0.05 * (hi - lo))
    stars = "****" if p < 1e-4 else "***" if p < 1e-3 else "**" if p < 1e-2 else "*" if p < 0.05 else "ns"
    bracket_y = hi + pad
    ax.plot([0, 0, 1, 1], [bracket_y - 0.5*pad, bracket_y,
                           bracket_y, bracket_y - 0.5*pad],
            color="0.25", lw=1.0)
    ax.text(0.5, bracket_y + 0.2*pad, f"{stars}\np = {p:.3g}",
            ha="center", va="bottom", fontsize=8)
    ax.set(ylabel="Innermost CT tumor layer density",
           ylim=(lo-pad, bracket_y+6*pad))
    save(fig,"G")
    print(f"S4G: Adeno n={len(ad)}, Squam n={len(sq)}, Mann–Whitney p={p:.6g}")
    print("Caution: repeated intervals may violate independence; innermost erosion layer approximates the center but is not necessarily the geometric center.")
    print(f"Saved panels A-G to {OUT}")

if __name__=="__main__":
    main()
