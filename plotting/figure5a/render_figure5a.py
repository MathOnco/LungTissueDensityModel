"""Reproduce published Figure 5A from the 80 validated final phenotype matrices."""
import csv
import sys
from pathlib import Path

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt

# Match the original manuscript's open-axis style on quantitative plots.
plt.rcParams.update({"axes.spines.top": False, "axes.spines.right": False})
import seaborn as sns
import numpy as np
from scipy.stats import ttest_ind

ROOT = Path(__file__).resolve().parents[2]
import sys
sys.path.insert(0, str(ROOT))
from figures.style import use_helvetica
use_helvetica()
sys.path.insert(0, str(ROOT / "experiments"))
from merge_figure5a import validate

SOURCE = ROOT / "resultsData/figure5A_dt200/jobs"
OUTPUT = ROOT / "plots/figure5A"


def main():
    groups = {}
    records = []
    for start, label in ((0, "High"), (1, "Low")):
        values = []
        for rep in range(1, 41):
            job = f"{start}_{rep}"
            row = validate(SOURCE / f"{job}.csv", job)
            if row["reached_target"] != "true":
                raise ValueError(f"{job}: did not reach the tumor-volume target")
            populations = np.array([[int(row[f"a{a}_g{g}"]) for g in range(5)]
                                    for a in range(5)], dtype=np.float64)
            total = populations.sum()
            if total <= 0:
                raise ValueError(f"{job}: empty tumor")
            avg_a = float((populations * np.arange(5)[:, None]).sum() / total)
            avg_g = float((populations * np.arange(5)[None, :]).sum() / total)
            if avg_a + avg_g <= 0:
                raise ValueError(f"{job}: undefined consumption fraction")
            fraction = avg_g / (avg_g + avg_a)
            values.append(fraction)
            records.append((label, rep, fraction, avg_g, avg_a,
                            int(row["stopping_day"])))
        groups[label] = np.asarray(values)

    OUTPUT.mkdir(parents=True, exist_ok=True)
    with (OUTPUT / "figure5a_values.csv").open("w", newline="") as f:
        writer = csv.writer(f)
        writer.writerow(("start_density", "replicate", "consumption_fraction",
                         "mean_consumption_phenotype", "mean_angiogenesis_phenotype",
                         "stopping_day"))
        writer.writerows(records)

    high, low = groups["High"], groups["Low"]
    test = ttest_ind(high, low, equal_var=False, alternative="two-sided")
    with (OUTPUT / "figure5a_statistics.csv").open("w", newline="") as f:
        writer = csv.writer(f)
        writer.writerow(("n_high", "n_low", "mean_high", "mean_low",
                         "median_high", "median_low", "t_statistic", "p_two_sided"))
        writer.writerow((len(high), len(low), high.mean(), low.mean(),
                         np.median(high), np.median(low), test.statistic, test.pvalue))

    # Render directly at the final manuscript panel size (340 x 792 px at 200 dpi).
    plt.rcParams.update({
        "font.size": 8,
        "axes.labelsize": 8,
        "xtick.labelsize": 8,
        "ytick.labelsize": 8,
    })
    fig, ax = plt.subplots(figsize=(1.7, 3.96), dpi=200)
    # Beeswarm placement prevents overlap while preserving each observed y-value.
    sns.swarmplot(
        data=[groups["High"], groups["Low"]],
        ax=ax,
        palette=["tab:blue", "tab:orange"],
        size=5,
        linewidth=0,
    )

    ymax = float(max(high.max(), low.max()))
    bracket_y = ymax + 0.055
    ax.plot([0, 0, 1, 1], [bracket_y - 0.015, bracket_y, bracket_y,
                            bracket_y - 0.015], color="0.25", lw=1.1)
    p = test.pvalue
    stars = "****" if p < 1e-4 else "***" if p < 1e-3 else "**" if p < 1e-2 else "*" if p < 0.05 else "ns"
    ax.text(0.5, bracket_y + 0.007, f"{stars}\np = {p:.3g}", ha="center", va="bottom", fontsize=8)
    ax.set_xticks([0, 1], ["High", "Low"])
    ax.set_xlabel("Start Density")
    ax.set_ylabel("Consumption fraction")
    ax.set_xlim(-0.5, 1.5)
    ax.set_ylim(max(0, min(high.min(), low.min()) - 0.05), bracket_y + 0.15)
    ax.spines["top"].set_visible(False)
    ax.spines["right"].set_visible(False)
    fig.tight_layout()
    fig.savefig(OUTPUT / "figure5a.png", dpi=200)
    fig.savefig(OUTPUT / "figure5a.pdf", dpi=200)
    plt.close(fig)
    print(f"Figure 5A: 40 high + 40 low validated. t={test.statistic:.6g}, p={p:.6g}")
    print(f"Means: high={high.mean():.4f}, low={low.mean():.4f}")
    print(f"Saved {OUTPUT / 'figure5a.png'}")


if __name__ == "__main__":
    main()
