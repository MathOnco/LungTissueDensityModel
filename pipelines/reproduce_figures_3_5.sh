#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
python plotting/figure3a/render_heatmaps.py
python plotting/figure3bc/render_profiles.py
python figures/figure3/assemble.py --pdf
python plotting/figure4AB/plot.py
python plotting/figure4bc/render_figure4bc.py
python figures/figure4/assemble.py --pdf
python plotting/figure5a/render_figure5a.py
