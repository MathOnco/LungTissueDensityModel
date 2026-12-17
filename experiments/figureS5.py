"""Run replicate 1 of all 150 Figure 3A combinations and plot growth kinetics."""
import argparse
import csv
import os
from run_java import ROOT, run_java

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--threads", type=int, default=os.cpu_count() or 1)
    p.add_argument("--plot-only", action="store_true")
    args = p.parse_args()
    densities = [.1, .2, .3, .5, .7, .9]
    jobs = [f"{d}_{a}_{g}_1" for d in reversed(range(6)) for a in range(5) for g in range(5)]
    out = ROOT / "resultsData/figureS5"
    if not args.plot_only:
        run_java("figure3aJobs", out.relative_to(ROOT), 30, 13500, 50000, args.threads, *jobs)
    import numpy as np
    import matplotlib.pyplot as plt
    from matplotlib.colors import Normalize
    from matplotlib.cm import ScalarMappable
    import sys
    sys.path.insert(0, str(ROOT))
    from figures.style import use_helvetica
    use_helvetica()
    plt.rcParams.update({"font.size":8, "axes.titlesize":8, "axes.labelsize":8,
                         "xtick.labelsize":8, "ytick.labelsize":8,
                         "axes.spines.top":False, "axes.spines.right":False})
    from matplotlib.colors import ListedColormap
    colors = plt.get_cmap("RdBu_r")(np.linspace(0, 1, 9))
    colors[4] = (.55, .55, .55, 1)
    cmap = ListedColormap(colors)
    norm = Normalize(-4,4)
    combined, panels = plt.subplots(4, 3, figsize=(7.2, 8.6), layout="constrained")
    max_days = np.zeros(6)
    for job in jobs:
        d,a,g,_ = map(int,job.split("_"))
        with (out / (job+".csv")).open(newline="") as f:
            rows = list(csv.DictReader(f))
        t = np.array([int(r["day"]) for r in rows])
        v = np.array([int(r["occupied_voxels"]) for r in rows])
        if t[0]!=0 or np.any(np.diff(t)<=0) or (v[-1]<13500 and t[-1]!=50000):
            raise ValueError(f"Incomplete trajectory: {job}")
        cells = np.array([int(r["tumor_cells"]) for r in rows], dtype=np.int64)
        if np.any(cells < 0):
            raise ValueError(f"Invalid cell count: {job}")
        v = np.array([int(r["volume_voxels"]) for r in rows])
        y = np.full(len(v),np.nan)
        y[v>0] = np.log10(v[v>0])
        max_days[d] = max(max_days[d], t[-1])
        panels.flat[d].plot(t,y,color=cmap(norm(a-g)),lw=.8,alpha=.85)
        panels.flat[d+6].plot(t,np.cbrt(v),color=cmap(norm(a-g)),lw=.8,alpha=.85)
    from matplotlib.ticker import MaxNLocator
    for d in range(6):
        for offset in (0,6):
            ax = panels.flat[d+offset]
            ax.set_title(f"Normal density {densities[d]:.1f}")
            ax.set_xlim(-.04*max_days[d],1.04*max_days[d])
            ax.xaxis.set_major_locator(MaxNLocator(4))
            ax.set_xlabel("Time (days)")
            ax.set_ylim((-0.2,4.3) if offset==0 else (-1,24))
            if d%3==0:
                ax.set_ylabel(r"Log$_{10}$ tumor volume (mm$^3$)" if offset==0 else "Cube root tumor volume (mm)")
            else:
                ax.tick_params(labelleft=False)
    for idx, letter in [(0,"A"),(6,"B")]:
        panels.flat[idx].set_title(letter,loc="left",fontsize=12,fontweight="bold")
    combined.colorbar(ScalarMappable(norm=norm,cmap=cmap),ax=panels,ticks=range(-4,5),label="Angiogenesis âˆ’ glucose consumption",shrink=.30, aspect=24, pad=.025)
    dest = ROOT / "plots/figureS5"
    dest.mkdir(parents=True,exist_ok=True)
    combined.savefig(dest/"combined_volume_trajectories.png",dpi=300)
    combined.savefig(dest/"combined_volume_trajectories.pdf")
    print("Plotted 150 trajectories:",dest)

if __name__ == "__main__":
    main()

