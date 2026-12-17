"""Run Figure 2D tumor growth, then render independent image stacks."""
from pathlib import Path
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]


def main():
    subprocess.run([sys.executable, str(ROOT / "experiments/figure2d.py")],
                   cwd=ROOT, check=True)
    subprocess.run([sys.executable, str(ROOT / "plotting/figure2d/render_snapshots.py")],
                   cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
