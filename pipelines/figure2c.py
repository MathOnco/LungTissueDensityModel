"""Run the Figure 2C simulation and then render its snapshots.

Open this file and click Run in VS Code. For plotting only, run
plotting/figure2c/render_snapshots.py directly instead.
"""
from pathlib import Path
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]


def main():
    subprocess.run([sys.executable, str(ROOT / "experiments" / "figure2c.py")],
                   cwd=ROOT, check=True)
    snapshots = ROOT / "resultsData" / "figure2C"
    subprocess.run([sys.executable, str(ROOT / "plotting" / "figure2c" / "render_snapshots.py"),
                    str(snapshots)], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
