"""Reproduce Figure 6F-I from existing CT profiles and scored sweep.

Run from repository root: python plotting/figure6/plot_f_to_i.py
No model simulations. Requires numpy, matplotlib, scipy.
"""
import csv
import argparse
from collections import Counter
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
from scipy.stats import t, ttest_ind

ROOT = Path(__file__).resolve().parents[2]
import sys
sys.path.insert(0, str(ROOT))
from figures.style import use_helvetica
use_helvetica()
import sys
sys.path.insert(0, str(ROOT))
from figures.style import use_helvetica
use_helvetica()
PATIENT = ROOT / "patientData" / "patientRows.csv"
ANALYSIS = ROOT / "resultsData" / "figure6_analysis"
OUT = ROOT / "plots" / "figure6"


def read(path):
    with path.open(newline="") as f:
        return list(csv.DictReader(f))


def save(fig, name):
    OUT.mkdir(parents=True, exist_ok=True)
    fig.savefig(OUT / f"figure6{name}.png", dpi=DPI)
    fig.savefig(OUT / f"figure6{name}.pdf")
    plt.close(fig)


def export(name, records, fields):
    with (ANALYSIS / name).open("w", newline="") as f:
        w = csv.DictWriter(f, fieldnames=fields)
        w.writeheader()
        w.writerows(records)


def main():
    global ANALYSIS, OUT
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
        ANALYSIS = ROOT / "resultsData" / "figure6_analysis_old_endo_death"
        OUT = ROOT / "plots" / "figure6_old_endo_death"
    if args.epi50:
        ANALYSIS = ROOT / "resultsData" / "figure6_analysis_epi50"
        OUT = ROOT / "plots" / "figure6_baseline_endo_epi50"
    if args.eq_0:
        ANALYSIS = ROOT / "resultsData" / "figure6_analysis_eq_0"
        OUT = ROOT / "plots" / "figure6_eq_0"
    if args.exclude_slowest:
        ANALYSIS = ROOT / "resultsData" / "figure6_analysis_no_slowest"
        OUT = ROOT / "plots" / "figure6_no_slowest"
    if args.extended:
        ANALYSIS = ROOT / "resultsData" / "figure6_analysis_extended"
        OUT = ROOT / "plots" / "figure6_extended"
    cases = read(ANALYSIS / "publication_cases.csv")
    if len(cases) != 45:
        raise ValueError(f"Expected 45 cases, got {len(cases)}")
    groups = {}
    for i, r in enumerate(cases):
        change = float(r["percent_volume_change"])
        if not np.isfinite(change):
            raise ValueError(f"Nonfinite volume change for case {i}")
        groups[i] = ("fast growing" if change > 65 else "slow growing", change)
    counts = Counter(g for g, _ in groups.values())
    print("Growth groups:", dict(counts))
    if counts["fast growing"] != 22 or counts["slow growing"] != 23:
        print("NOTE: group sizes differ from manuscript (22 fast, 23 slow)")

    # F: observed volume growth, using the full case distribution.
    fig, ax = plt.subplots(figsize=panel_inches("F"), layout="constrained")
    # Overlaid histograms as in the original figure, with finer shared bins.
    fast = [v for g, v in groups.values() if g == "fast growing"]
    slow = [v for g, v in groups.values() if g == "slow growing"]
    # Half-width bins: 0, 16.6665, 33.333, 49.9995, 66.666, ...
    # The 66.666% edge lies between the observed slow maximum (64.57%)
    # and fast minimum (68.63%), so no bin contains both groups.
    bins = np.arange(37, dtype=float) * (33.333 / 2)
    for values, group, color in [
        (fast, "fast growing", "tab:blue"),
        (slow, "slow growing", "tab:orange"),
    ]:
        ax.hist(values, bins=bins, alpha=0.5, color=color,
                label=f"{group} (n={len(values)})")
    ax.set_xlim(0, 600)
    ax.set(xlabel="Percent tumor volume change", ylabel="Number of patient intervals")
    ax.legend()
    save(fig, "F")

    # Joint best fits for G and existing exports.
    scored = read(ANALYSIS / "scored_sweep.csv")
    if len(scored) != (33750 if args.extended else 28125):
        raise ValueError(f"Expected {33750 if args.extended else 28125} scored simulations, got {len(scored)}")
    best = {}
    for r in scored:
        i = int(r["case_index"])
        if not 0 <= i < len(cases):
            raise ValueError("Invalid case index")
        score = float(r["overall_score"])
        if not np.isfinite(score):
            raise ValueError("Nonfinite overall score")
        # Stable, explicit tie-break: higher layer score, then day score,
        # then lexicographically smaller parameter tuple.
        key = (score, float(r["layer_score"]), float(r["day_score"]),
               -float(r["angiogenesis"]), -float(r["glycolysis"]),
               -float(r["division_rate"]), -float(r["movement_rate"]))
        if i not in best or key > best[i][0]:
            best[i] = (key, r)
    if len(best) != 45:
        raise ValueError("Missing best fits")

    fit_rows = []
    for i in range(45):
        r = best[i][1]
        fit_rows.append({
            "case_index": i, "growth_group": groups[i][0],
            "percent_volume_change": groups[i][1],
            "overall_score": float(r["overall_score"]),
            "layer_score": float(r["layer_score"]),
            "angiogenesis": float(r["angiogenesis"]),
            "glycolysis": float(r["glycolysis"]),
            "division_rate_log10": float(r["division_rate"]),
            "movement_rate_log10": float(r["movement_rate"]),
            "rate_log10_sum": float(r["division_rate"]) + float(r["movement_rate"]),
            "phenotype_difference": float(r["angiogenesis"]) - float(r["glycolysis"]),
        })
    export("figure6_best_fits.csv", fit_rows, list(fit_rows[0]))

    def compare(panel, column, ylabel):
        fast = np.array([r[column] for r in fit_rows if r["growth_group"] == "fast growing"])
        slow = np.array([r[column] for r in fit_rows if r["growth_group"] == "slow growing"])
        test = ttest_ind(fast, slow, equal_var=False, alternative="two-sided")
        p = test.pvalue
        difference = fast.mean() - slow.mean()
        vf = fast.var(ddof=1) / len(fast)
        vs = slow.var(ddof=1) / len(slow)
        se = np.sqrt(vf + vs)
        df = (vf + vs)**2 / (vf**2/(len(fast)-1) + vs**2/(len(slow)-1))
        margin = t.ppf(0.975, df) * se
        ci = (difference - margin, difference + margin)
        fig, ax = plt.subplots(figsize=panel_inches("H" if panel == "H_ratio" else panel), layout="constrained")
        sns.swarmplot(data=[fast, slow], ax=ax, palette=["tab:blue", "tab:orange"],
                      size=5, alpha=0.85, warn_thresh=1)
        ax.set_xticks([0,1], ["fast growing", "slow growing"])
        ax.set_xlim(-0.5, 1.5)
        ax.set(ylabel=ylabel)
        if panel == "H":
            ax.yaxis.label.set_y(0.45)
        stars = "****" if p < 1e-4 else "***" if p < 1e-3 else "**" if p < 1e-2 else "*" if p < 0.05 else "ns"
        ymin, ymax = ax.get_ylim()
        span = ymax - ymin
        bracket_y = max(fast.max(), slow.max()) + 0.04 * span
        ax.plot([0, 0, 1, 1], [bracket_y - 0.025 * span, bracket_y,
                               bracket_y, bracket_y - 0.025 * span],
                color="0.25", lw=1.0)
        ax.text(0.5, bracket_y + 0.01 * span, f"{stars}\np = {p:.3g}",
                ha="center", va="bottom", fontsize=8)
        ax.set_ylim(ymin, bracket_y + 0.30 * span)
        save(fig, panel)
        print(f"6{panel}: fast mean={fast.mean():.4f}, slow mean={slow.mean():.4f}, Welch p={p:.6g}, mean difference={difference:.4f}, 95% CI=({ci[0]:.4f}, {ci[1]:.4f}), df={df:.2f}")

    compare("G", "rate_log10_sum", "log10(movement × division rate)")
    compare("H", "phenotype_difference", "Angiogenesis − glycolysis phenotype")

    # Sensitivity analysis on actual mechanistic phenotype multipliers.
    # Angiogenesis: [0,1,2,4,8]; glycolysis: [1,2,4,8,16].
    # The two multipliers act through different mechanisms; this is a
    # parameter ratio, not a calibrated biological effect-size ratio.
    angiogenesis_factors = (0., 1., 2., 4., 8.)
    glycolysis_factors = (1., 2., 4., 8., 16.)
    for row in fit_rows:
        a, g = int(row["angiogenesis"]), int(row["glycolysis"])
        if a != row["angiogenesis"] or g != row["glycolysis"] or not (0 <= a < 5 and 0 <= g < 5):
            raise ValueError("Invalid phenotype index for multiplier ratio")
        row["phenotype_multiplier_ratio"] = angiogenesis_factors[a] / glycolysis_factors[g]
    export("figure6_best_fits.csv", fit_rows, list(fit_rows[0]))
    compare("H_ratio", "phenotype_multiplier_ratio", "Angiogenesis / glycolysis multiplier")

    # I: reproduce PatientGA.py LayersInToLayersOut on historical dcmEnd.
    # Historical layer 0 is outside the tumor; exclude it and use only
    # only the three innermost interior layers shared by every case.
    # The original workflow cross-checked historical and reconstructed CT
    # interior layers. Only the derived reconstructed means are distributed.
    by_group = {"fast growing": [[] for _ in range(3)],
                "slow growing": [[] for _ in range(3)]}
    reconstructed = {int(r["case_index"]): r for r in read(ANALYSIS / "ct_layer_profiles.csv")}
    central_means = {group: [] for group in by_group}
    for i in range(45):
        modern = reconstructed[i]
        n = int(modern["layer_count"])
        if n < 3:
            raise ValueError(f"Fewer than three interior layers for case {i}")
        central = [float(modern[f"layer_{j}"]) for j in range(n-1,n-4,-1)]
        for layer, density in enumerate(central):
            by_group[groups[i][0]][layer].append(density)
        central_means[groups[i][0]].append(np.mean(central))
    
    fig, ax = plt.subplots(figsize=panel_inches("I"), layout="constrained")
    summary = []
    for group, color in [("fast growing", "tab:blue"), ("slow growing", "tab:orange")]:
        means, lower, upper, counts = [], [], [], []
        for layer, observations in enumerate(by_group[group]):
            values = np.asarray(observations, dtype=float)
            n = len(values)
            counts.append(n)
            mean = float(values.mean()) if n else float("nan")
            margin = (float(t.ppf(0.975, n-1) * values.std(ddof=1) / np.sqrt(n))
                      if n >= 2 else float("nan"))
            means.append(mean)
            lower.append(mean - margin)
            upper.append(mean + margin)
            summary.append(dict(group=group, layer_from_center=layer,
                                mean_density=mean, ci95_lower=lower[-1],
                                ci95_upper=upper[-1], n_cases=n))
        x = np.arange(3)
        ax.plot(x, means, label=group, color=color)
        ax.fill_between(x, lower, upper, color=color, alpha=0.18)
        print(f"6I {group}: cases per layer (center outward) = {counts}")
        print(f"6I {group}: mean density = {[round(v, 4) for v in means]}")
    ax.set(xlabel="Layer from center outward", ylabel="CT-derived density")
    ax.set_xticks(range(3))
    tests = []
    def density_test(label, fast, slow):
        p = float(ttest_ind(fast, slow, equal_var=False).pvalue)
        stars = '****' if p < 1e-4 else '***' if p < 1e-3 else '**' if p < 1e-2 else '*' if p < 0.05 else 'ns'
        tests.append(dict(comparison=label, p_value=p, significance=stars))
        print(f'6I {label}: Welch p={p:.6g}')
        return p, stars
    for layer in range(3):
        p, stars = density_test(str(layer), by_group['fast growing'][layer], by_group['slow growing'][layer])
        ax.text(layer, 0.98, f'{stars}\np = {p:.3g}', transform=ax.get_xaxis_transform(), ha='center', va='top', fontsize=8)
    p, stars = density_test('three-layer mean', central_means['fast growing'], central_means['slow growing'])
    ax.set_title(f'Three-layer mean: {stars}, p = {p:.3g}', fontsize=8)
    ymin, ymax = ax.get_ylim()
    ax.set_ylim(ymin, ymax + 0.40 * (ymax-ymin))
    ax.margins(x=0.22)
    export('figure6I_welch_tests.csv', tests, list(tests[0]))
    ax.legend(loc="lower left")
    save(fig, "I")
    export("figure6I_layer_summary.csv", summary, list(summary[0]))
    print("6I: using exported reconstructed interior layer means")
    print(f"Saved F-I figures to {OUT}")


if __name__ == "__main__":
    main()
