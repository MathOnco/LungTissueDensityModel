"""Run Figure 2C wound healing. Open this file and click Run in VS Code."""
from pathlib import Path
import argparse
from run_java import ROOT, run_java
import shutil

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--mode", choices=("standard", "region90", "center90"), default="region90")
    parser.add_argument("--days", type=int, default=None)
    args = parser.parse_args()
    if args.mode in ("region90", "center90"):
        task, name, days, stop = "figure2cCenter90", "region90.csv", 20000, True
    else:
        task, name, days, stop = "figure2c", "wound_healing.csv", 605, False
    output_dir = ROOT / "resultsData" / "figure2C"
    output = output_dir / name
    snapshots = output_dir
    if output_dir.exists():
        shutil.rmtree(output_dir)
    output_dir.mkdir(parents=True)
    run_java(task, "patientData/example.txt", output.relative_to(ROOT),
             args.days if args.days is not None else days, str(stop).lower(), snapshots.relative_to(ROOT))
    print(f"Saved: {output}")
    print(f"Numerical snapshots: {snapshots}")

if __name__ == "__main__":
    main()
