#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
python plotting/figure6/plot_scores.py --old-endo-death
python plotting/figure6/plot_f_to_i.py --old-endo-death
python figures/figure6/assemble.py --old-endo-death --pdf
python plotting/supplementary/plot_figure_s4.py
python figures/figureS4/assemble.py --pdf
