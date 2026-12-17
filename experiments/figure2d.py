"""Run Figure 2D tumor growth only; click Run in VS Code."""
import argparse
from run_java import ROOT, run_java
import shutil


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--days", type=int, default=1500)
    parser.add_argument('--phenotype', nargs=2, type=int, choices=range(5), default=[1, 1])
    args = parser.parse_args()
    a, c = args.phenotype
    output_dir = ROOT / ("resultsData/figure2D_fixed" if (a, c) == (2, 1) else f"resultsData/figure2D_fixed_{a}_{c}")
    output = output_dir / "tumor_growth.csv"
    snapshots = output_dir
    if output_dir.exists():
        shutil.rmtree(output_dir)
    output_dir.mkdir(parents=True)
    run_java("figure2d", "patientData/example.txt", output.relative_to(ROOT),
             args.days, snapshots.relative_to(ROOT), a, c)
    print(f"Saved: {output}")
    print(f"Snapshots: {snapshots}")


if __name__ == "__main__":
    main()
