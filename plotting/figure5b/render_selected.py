#!/usr/bin/env python3
"""Package and render reproducible Figure 5B panels at matched tumor burdens.

Run once on a machine with the full local Figure 5B simulation snapshots.
Commit the resulting figure_data/ directory and figures/ directory alongside
this script. Later, rerun with --from-repo to render from tracked data alone.
"""
import argparse
import csv
import hashlib
import json
import shutil
from pathlib import Path

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import matplotlib.image as mpimg
import numpy as np
import pyvista as pv

from render_final_snapshots import ROOT, load_snapshot, render

CASES = (
    ("0_8", "early", 12213, 675),
    ("0_8", "late", 14463, 10800),
    ("1_8", "early", 855, 675),
    ("1_8", "late", 2618, 10800),
)
HERE = Path(__file__).resolve().parent
DATA = ROOT / "plots/figure5B_dt200/figure_data"
FIGURES = ROOT / "plots/figure5B_dt200/figures"


def digest(path):
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input", type=Path, default=ROOT / "resultsData/figure5B_dt200/jobs")
    parser.add_argument("--from-repo", action="store_true",
                        help="Only read the four tracked snapshots; no local simulation data needed")
    args = parser.parse_args()
    DATA.mkdir(parents=True, exist_ok=True)
    FIGURES.mkdir(parents=True, exist_ok=True)
    records = []
    for job, stage, day, threshold in CASES:
        name = f"{job}_{stage}_day_{day:06d}"
        target = DATA / f"{name}.csv.gz"
        if not args.from_repo:
            source = args.input / job / f"day_{day:06d}.csv.gz"
            if not source.is_file():
                raise FileNotFoundError(f"Exact requested snapshot is missing: {source}")
            if source.resolve() != target.resolve():
                shutil.copyfile(source, target)
        if not target.is_file():
            raise FileNotFoundError(target)
        fields = load_snapshot(target)
        occupied = int(np.count_nonzero(fields["tumor_population"] > 0))
        if occupied < threshold:
            raise ValueError(f"{name}: {occupied} occupied voxels, expected >= {threshold}")
        if stage == "early" and occupied >= 13500:
            raise ValueError(f"{name}: early frame unexpectedly reached stopping threshold")
        image = FIGURES / f"{name}.png"
        plotter = pv.Plotter(off_screen=True, window_size=(430, 430))
        try:
            plotter.set_background("black")
            render(plotter, fields, f"{'High' if job == '0_8' else 'Low'} density", day)
            plotter.screenshot(str(image))
        finally:
            plotter.close()
        records.append({
            "job": job, "stage": stage, "day": day,
            "occupied_tumor_voxels": occupied,
            "fraction_of_stopping_target": occupied / 13500,
            "snapshot": target.name, "snapshot_sha256": digest(target),
            "image": image.name,
        })
        print(f"{name}: {occupied} voxels ({occupied / 13500:.2%} of target)", flush=True)

    with (DATA / "selection.csv").open("w", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=list(records[0]))
        writer.writeheader()
        writer.writerows(records)

    fig, axes = plt.subplots(2, 2, figsize=(12, 12), facecolor="black",
                             layout="constrained")
    for i, row in enumerate([records[j] for j in (0, 2, 1, 3)]):
        ax = axes[i // 2, i % 2]
        ax.imshow(mpimg.imread(FIGURES / row["image"]))
        ax.axis("off")
        ax.set_title(
            f"{'High' if row['job'] == '0_8' else 'Low'} density · "
            f"{row['stage'].title()} · day {row['day']} · "
            f"{row['fraction_of_stopping_target']:.1%} of target",
            color="white", fontsize=12,
        )
    output = FIGURES / "figure5b_selected.png"
    fig.savefig(output, dpi=180, facecolor=fig.get_facecolor())
    plt.close(fig)
    print(f"Saved {output}", flush=True)


if __name__ == "__main__":
    main()
