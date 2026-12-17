"""Aggregate Figure 3B/C replicate profiles by equal-weight mean per layer."""
import csv
import statistics
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DATA = ROOT / "resultsData/figure3BC"
VARIABLES = ("tumor", "epi", "endo", "glucose")
REPEATS = 4

def main():
    for panel in ("B", "C"):
        files = [DATA / f"figure3{panel}_rep{repeat:02d}.csv"
                 for repeat in range(1, REPEATS + 1)]
        missing = [str(path) for path in files if not path.is_file()]
        if missing:
            raise FileNotFoundError("Missing replicates: " + ", ".join(missing))
        runs = []
        for path in files:
            with path.open(newline="") as handle:
                rows = list(csv.DictReader(handle))
            runs.append({int(row["depth_mm"]): row for row in rows})
        layers = sorted(set.intersection(*(set(run) for run in runs)))
        if not layers:
            raise ValueError(f"No common layers for Figure 3{panel}")
        output = DATA / f"figure3{panel}.csv"
        with output.open("w", newline="") as handle:
            writer = csv.writer(handle)
            writer.writerow(["depth_mm", *VARIABLES, "replicates"])
            for layer in layers:
                writer.writerow([layer, *(statistics.mean(
                    float(run[layer][name]) for run in runs) for name in VARIABLES),
                    len(runs)])
        print(f"Figure 3{panel}: averaged {len(runs)} replicates across {len(layers)} layers -> {output}")

if __name__ == "__main__":
    main()
