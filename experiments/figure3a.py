"""Generate Figure 3A numerical sweep; independent models use all available CPU threads."""
import argparse
import csv
import os
from run_java import ROOT, run_java


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--side", type=int, default=30)
    parser.add_argument("--target", type=int, default=13500)
    parser.add_argument("--max-days", type=int, default=50000)
    parser.add_argument("--threads", type=int, default=os.cpu_count() or 1)
    args = parser.parse_args()
    output_dir = ROOT / "resultsData/figure3A_dt200"
    output_dir.mkdir(parents=True, exist_ok=True)
    replicated = output_dir / "heatmap_replicates.csv"
    run_java("figure3a", replicated.relative_to(ROOT),
             args.side, args.target, args.max_days, args.threads)


if __name__ == "__main__":
    main()
