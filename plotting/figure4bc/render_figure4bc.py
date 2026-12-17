"""Reproduce Figure 4B and 4C from existing Figure 4BC job CSVs (no simulations)."""
import csv
from collections import defaultdict
from pathlib import Path

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt

# Match the original manuscript's open-axis style on quantitative plots.
plt.rcParams.update({"axes.spines.top": False, "axes.spines.right": False})
import numpy as np
import seaborn as sns

ROOT = Path(__file__).resolve().parents[2]
import sys
sys.path.insert(0, str(ROOT))
from figures.style import use_helvetica
use_helvetica()
# Original simulations save every 20 days; the paper plots every 100 days.
DATA = ROOT / "resultsData/figure4BC_seed1000"
OUT = ROOT / "plots/figure4BC_seed1000_interval100"
DENSITIES = (0.1, 0.3, 0.5, 0.7, 0.9)
MUTATIONS = (0.001, 0.01, 0.1)
REPLICATES = range(1, 11)

# Match the typography used in the Figure 4A source panel.
plt.rcParams.update({"font.size": 8, "axes.titlesize": 8, "axes.labelsize": 8,
                     "xtick.labelsize": 8, "ytick.labelsize": 8,
                     "legend.fontsize": 8, "legend.title_fontsize": 8})


def read_job(di, mi, rep):
    job = f"{di}_{mi}_{rep:02d}"
    directory = DATA / job
    with (directory / "summary.csv").open(newline="") as f:
        summary_rows = list(csv.DictReader(f))
    if len(summary_rows) != 1:
        raise ValueError(f"{job}: expected one summary row")
    summary = summary_rows[0]
    if (summary["job_id"] != job
        or not np.isclose(float(summary["density"]), DENSITIES[di])
        or not np.isclose(float(summary["mutation_probability"]), MUTATIONS[mi])
        or int(summary["replicate"]) != rep
        or int(summary["initial_cells"]) != 1000
        or int(summary["sampling_interval"]) != 20):
        raise ValueError(f"{job}: summary parameters do not match job ID")
    by_day = defaultdict(dict)
    with (directory / "phenotypes.csv").open(newline="") as f:
        for row in csv.DictReader(f):
            day, a, g, count = (int(row[k]) for k in
                                ("day", "angiogenesis", "glycolysis", "cell_count"))
            if not (0 <= a <= 4 and 0 <= g <= 4 and count >= 0):
                raise ValueError(f"{job}: invalid phenotype or population")
            if (a, g) in by_day[day]:
                raise ValueError(f"{job}: duplicate phenotype at day {day}")
            by_day[day][a, g] = count
    expected = {(a, g) for a in range(5) for g in range(5)}
    series = {}
    for day, counts in by_day.items():
        if set(counts) != expected:
            raise ValueError(f"{job}: incomplete phenotype matrix at day {day}")
        total = sum(counts.values())
        if total <= 0:
            raise ValueError(f"{job}: no tumor cells at day {day}")
        a_mean = sum(a * n for (a, g), n in counts.items()) / total
        g_mean = sum(g * n for (a, g), n in counts.items()) / total
        series[day] = (g_mean, a_mean)
    end_day = int(summary["days"])
    if end_day not in series or 0 not in series:
        raise ValueError(f"{job}: missing first or terminal sample")
    if sum(by_day[end_day].values()) != int(summary["tumor_population"]):
        raise ValueError(f"{job}: terminal population disagrees with summary")
    return summary, series


def main():
    jobs = {}
    for di in range(5):
        for mi in range(3):
            for rep in REPLICATES:
                jobs[di, mi, rep] = read_job(di, mi, rep)
    OUT.mkdir(parents=True, exist_ok=True)

    # B: mean of per-run final consumption fractions, equal weight per replicate.
    fractions = np.empty((3, 5))
    with (OUT / "figure4b_values.csv").open("w", newline="") as f:
        writer = csv.writer(f)
        writer.writerow(("density", "mutation_probability", "n", "mean_consumption_fraction", "sd"))
        for mi, mutation in enumerate(MUTATIONS):
            for di, density in enumerate(DENSITIES):
                values = []
                for rep in REPLICATES:
                    _, series = jobs[di, mi, rep]
                    g, a = series[max(series)]
                    if g + a == 0:
                        raise ValueError(f"{di}_{mi}_{rep:02d}: zero phenotype denominator")
                    values.append(g / (g + a))
                fractions[mi, di] = np.mean(values)
                writer.writerow((density, mutation, len(values),
                                 np.mean(values), np.std(values, ddof=1)))

    fig, ax = plt.subplots(figsize=(3.15, 3.15))
    image = ax.imshow(fractions, origin="lower", aspect="auto", cmap=sns.color_palette("rocket", as_cmap=True),
                      vmin=float(fractions.min()), vmax=float(fractions.max()))
    ax.set_xticks(range(5), [str(x) for x in DENSITIES])
    ax.set_yticks(range(3), [str(x) for x in MUTATIONS])
    ax.set_xlabel("density")
    ax.set_ylabel("Mutation Probability")
    fig.colorbar(image, ax=ax, label="Consumption fraction")
    fig.tight_layout()
    fig.savefig(OUT / "figure4b.png", dpi=200)
    fig.savefig(OUT / "figure4b.pdf", dpi=200)
    plt.close(fig)

    # C: mean replicate trajectories at mutation probability 0.01.
    # Restrict each density's mean to days observed in all 10 runs, avoiding
    # survivor-only averaging after shorter simulations have terminated.
    fig, ax = plt.subplots(figsize=(3.15, 3.15))
    max_phenotype = 0.0
    with (OUT / "figure4c_trajectories.csv").open("w", newline="") as f:
        writer = csv.writer(f)
        writer.writerow(("density", "day", "n", "mean_consumption", "mean_angiogenesis"))
        for di, density in enumerate(DENSITIES):
            series_list = [jobs[di, 1, rep][1] for rep in REPLICATES]
            shared_days = sorted(day for day in set.intersection(*(set(s) for s in series_list)) if day % 100 == 0)
            if len(shared_days) < 2:
                raise ValueError(f"density {density}: insufficient common sampled days")
            points = np.array([np.mean([s[day] for s in series_list], axis=0)
                               for day in shared_days])
            max_phenotype = max(max_phenotype, float(points.max()))
            for day, (g, a) in zip(shared_days, points):
                writer.writerow((density, day, 10, g, a))
            ax.plot(points[:, 0], points[:, 1], linestyle="None", marker="o", markersize=3,
                    linewidth=1.2, label=f"{density:.1f}")
    limit = max_phenotype * 1.03
    ax.plot([0, limit], [0, limit], "k--", linewidth=1, alpha=0.7)
    ax.set(xlabel="Average Consumption Phenotype",
           ylabel="Average Angiogenesis Phenotype", xlim=(0, limit), ylim=(0, limit),
           title="Evolution Trajectories: Mutation Prob. 0.01")
    ax.set_aspect("equal", adjustable="box")
    ax.legend(title="density", fontsize=8, frameon=False)
    fig.tight_layout()
    fig.savefig(OUT / "figure4c.png", dpi=200)
    fig.savefig(OUT / "figure4c.pdf", dpi=200)
    plt.close(fig)
    print(f"Validated {len(jobs)} jobs. Saved Figure 4B/C plots and numeric CSVs in {OUT}")


if __name__ == "__main__":
    main()
