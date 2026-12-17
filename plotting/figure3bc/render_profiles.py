"""Render Figure 3B/C in the published two-panel style."""
import csv
import sys
from pathlib import Path
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt

# Preserve the original open-axis style on quantitative panels.
plt.rcParams.update({"axes.spines.top": False, "axes.spines.right": False})
from matplotlib.patches import Rectangle

ROOT = Path(__file__).resolve().parents[2]
import sys
sys.path.insert(0, str(ROOT))
from figures.style import use_helvetica
use_helvetica()
DATA = ROOT / "resultsData/figure3BC_fixed"
OUTPUT = ROOT / "plots/figure3BC"
sys.path.insert(0, str(ROOT))
from figures.style import BLUE_HIGHLIGHT, GREEN_HIGHLIGHT

FONT_SIZE = 8
PANEL_LABEL_SIZE = 12

def main():
    OUTPUT.mkdir(parents=True, exist_ok=True)
    fig = plt.figure(figsize=(6.5, 2.75), facecolor="white")
    axes = (fig.add_axes([0.11, 0.26, 0.34, 0.55]),
            fig.add_axes([0.61, 0.26, 0.34, 0.55]))
    for ax, panel, title in zip(
        axes, ("B", "C"),
        ("Angiogenesis in Low Density", "Consumption in High Density")
    ):
        with (DATA / f"figure3{panel}.csv").open(newline="") as handle:
            rows = list(csv.DictReader(handle))
        x = [int(r["depth_mm"]) for r in rows]
        for key, label, color in (
            ("tumor", "tumor", "tab:blue"),
            ("epi", "epi", "tab:orange"),
            ("endo", "endo", "tab:green"),
            ("glucose", "glucose", "tab:red")
        ):
            ax.plot(x, [float(r[key]) for r in rows], color=color, label=label, lw=1.5)
        ax.set_title(title, fontsize=FONT_SIZE)
        ax.set_xlabel("mm Depth into Tumor", fontsize=FONT_SIZE)
        ax.set_ylabel("Proportion of Normal Density", fontsize=FONT_SIZE)
        ax.set_xlim(0, 8)
        ax.tick_params(labelsize=FONT_SIZE)
        if panel == "B":
            ax.legend(fontsize=FONT_SIZE, loc="upper left", frameon=False, labelspacing=0.22, handlelength=1.5, handletextpad=0.4, borderaxespad=0.25)
        for spine in ax.spines.values():
            spine.set_color("#777777")
    # Frames are fixed in figure coordinates. The plotting axes are inset
    # independently, leaving room for every title, tick, and axis label.
    for left, panel, color in ((0.02, "B", BLUE_HIGHLIGHT),
                               (0.52, "C", GREEN_HIGHLIGHT)):
        fig.add_artist(Rectangle(
            (left, 0.10), 0.46, 0.84, transform=fig.transFigure,
            fill=False, edgecolor=color, linewidth=3.0, clip_on=False
        ))
        fig.text(left + 0.025, 0.885, panel, fontsize=PANEL_LABEL_SIZE,
                 ha="left", va="top")

    fig.savefig(OUTPUT / "profiles.png", dpi=180)

    fig.savefig(OUTPUT / "profiles.pdf", dpi=180)
    plt.close(fig)
    print(f"Saved {OUTPUT / 'profiles.png'}")

if __name__ == "__main__":
    main()
