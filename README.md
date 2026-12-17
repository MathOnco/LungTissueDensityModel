This repository accompanies the manuscript *The impact of normal tissue density on the evolution of glycolytic and angiogenic phenotypes in a 3D whole-tumor model of lung cancer*.

The model represents normal epithelial cells, endothelial cells and tumor cells on a three-dimensional grid, together with a diffusible glucose field. Cell populations compete for space and glucose; endothelial populations supply glucose. Tumor cells have two heritable traits: glycolytic phenotype (glucose consumption) and angiogenic phenotype (promotion of vascular growth). Each trait has five levels, indexed from 0 to 4. Simulations can hold these traits fixed or allow them to evolve through mutation.

The model is implemented in Java using the Hybrid Automata Library (HAL). Python scripts analyze numerical outputs and generate manuscript figures.

## Repository overview

This is a research reproducibility repository, not a clinical prediction tool. It contains the original model, experiment code, archived numerical results, analysis scripts and publicly reproducible figures.

| Directory | Purpose |
|---|---|
| core/sharedmodel/ | Biological model and simulation experiments |
| core/HAL/ | Supporting spatial modeling and visualization library |
| experiments/ | Experiment launchers and numerical analysis |
| resultsData/ | Archived numerical results and derived analysis inputs |
| plotting/ | Individual figure panel generation |
| plots/ | Generated panels and intermediate outputs |
| figures/ | Figure assembly scripts and assembled figures |
| pipelines/ | Multi-step reproduction workflows |

The workflow is Java simulation → numerical results → Python analysis and plotting → manuscript figure. Archived results let readers reproduce figures without repeating expensive simulations.

## Scientific experiments

| Figure | Scientific purpose |
|---|---|
| 1 | Model overview |
| 2 | Normal tissue homeostasis and tumor growth in a patient-derived environment |
| 3 | Effects of tissue density and fixed phenotypes on tumor growth and spatial profiles |
| 4 | Tumor phenotype evolution across tissue densities and mutation rates |
| 5 | Influence of the initial spatial environment on evolutionary outcomes |
| 6 | Comparison of simulations with longitudinal lung tumor measurements |
| S4 | Supplementary clinical analysis |
| S5 | Growth trajectories across tissue densities and fixed phenotypes |

Original patient images and segmentations are not distributed. Figures 2 and 5B therefore cannot be regenerated from the public inputs; their source code is retained for transparency. Figures 3, 4, 5A, 6, S4 and S5 can be regenerated from archived numerical results.

## Where to begin

- **Watch the model live** to understand the model visually, without patient data.
- **Reproduce figures from archived results** to regenerate the available paper figures without rerunning simulations.
- **Run new simulations** to explore the original experiment code. The central model implementation is core/sharedmodel/SharedTumorModel.java.

## Quick start

```sh
git clone https://github.com/MathOnco/LungTissueDensityModel.git
cd LungTissueDensityModel
```

## Watch the model live

Install JDK 25 and Gradle 9.3+ and run from the repository root:

```sh
gradle watchTumor "-PexperimentArgs=0.0@@0.5"
gradle watchTumor "-PexperimentArgs=0.01@@0.5"
```

The first command shows a fixed-phenotype tumor starting at (1,1); the second enables evolution starting at (0,0). Both use synthetic tissue of density 0.5, 1,000 initial tumor cells and the same random seed. The windows display central cross-sections of glucose, endothelial density, epithelial density and tumor density. The evolving example also displays cell-count-weighted mean glycolytic and angiogenic phenotype indices (black = 0, white = 4, blue = no tumor). Stop with Ctrl+C. No patient inputs or archived results are needed or modified.

## Reproduce figures from archived results

Install Python 3.11 and dependencies (using Conda):

```sh
conda create --prefix ./.venv python=3.11 -y
conda activate ./.venv
python -m pip install numpy matplotlib seaborn scipy pillow pymupdf pyvista
```

Download Nimbus Sans Regular and set the font path.

Windows PowerShell:

```powershell
$font = Join-Path $HOME "NimbusSans-Regular.otf"
Invoke-WebRequest https://raw.githubusercontent.com/ArtifexSoftware/urw-base35-fonts/master/fonts/NimbusSans-Regular.otf -OutFile $font
$env:LUNG_HELVETICA_FONT = $font
```

macOS/Linux:

```sh
curl -L https://raw.githubusercontent.com/ArtifexSoftware/urw-base35-fonts/master/fonts/NimbusSans-Regular.otf -o "$HOME/NimbusSans-Regular.otf"
export LUNG_HELVETICA_FONT="$HOME/NimbusSans-Regular.otf"
```

Run these commands from the repository root in any shell:

```sh
python plotting/figure3a/render_heatmaps.py
python plotting/figure3bc/render_profiles.py
python figures/figure3/assemble.py --pdf
python plotting/figure4AB/plot.py
python plotting/figure4bc/render_figure4bc.py
python figures/figure4/assemble.py --pdf
python plotting/figure5a/render_figure5a.py
python plotting/figure6/plot_scores.py --old-endo-death
python plotting/figure6/plot_f_to_i.py --old-endo-death
python figures/figure6/assemble.py --old-endo-death --pdf
python plotting/supplementary/plot_figure_s4.py
python figures/figureS4/assemble.py --pdf
python experiments/figureS5.py --plot-only
```

Alternatively, Bash users can run pipelines/reproduce_figures_3_5.sh and pipelines/reproduce_figure6.sh using bash, followed by the S5 command above.

| Figure | Archived inputs (under resultsData/) | Final PDF |
|---|---|---|
| 3 | figure3A_dt200; figure3BC_fixed | figures/figure3/figure3.pdf |
| 4 | figure4BC_seed1000 | figures/figure4/figure4.pdf |
| 5A | figure5A_dt200/jobs | plots/figure5A/figure5a.pdf |
| 6 | figure6_old_endo_death; figure6_analysis_old_endo_death | figures/figure6/old_endo_death/figure6.pdf |
| S4 | figure6_analysis_old_endo_death | figures/figureS4/figureS4.pdf |
| S5 | figureS5 | plots/figureS5/combined_volume_trajectories.pdf |
| 2, 5B | Withheld spatial data | Not distributed |

Figure 4 records 20-day simulation sampling and uses 100-day plotting intervals. Figure 6 uses the final endothelial death rate 0.000435; the historical directory suffix old_endo_death denotes this published configuration. The 28,125 sweep outputs use local case indices.

## Simulation source

Original Java model and experiment entry points are in core/HAL, core/sharedmodel and experiments. New simulations require JDK 25 and Gradle 9.3+, and authorized clinical inputs where applicable. The optional generate_figure_data.py adapter is not simulation-tested; it defaults to dry run. Figure reproduction was tested from archived inputs, not newly rerun simulations. Cluster-specific orchestration is omitted.

## Run new simulations

Use a separate checkout if running original experiment scripts: several write to the archived results paths. The commands below use new output directories instead. Install JDK 25 and Gradle 9.3+ first.

```sh
python experiments/generate_figure_data.py 3bc --output regenerated/figure3bc
python experiments/generate_figure_data.py 4 --output regenerated/figure4
```

These commands print the proposed simulation invocation without running it. Append --run to execute it. The full batches may be computationally expensive. The adapter has not been validated by rerunning the full published batches.

For the original experiment entry points and provenance:

| Figure | Simulation source | Analysis / plotting source |
|---|---|---|
| 2 | experiments/figure2c.py; experiments/figure2d.py | pipelines/figure2c.py; pipelines/figure2d.py |
| 3A | core/sharedmodel/Figure3AJobs.java | experiments/merge_figure3a.py; plotting/figure3a/ |
| 3B/C | experiments/figure3bc.py | plotting/figure3bc/ |
| 4 | experiments/figure4bc.py | plotting/figure4AB/; plotting/figure4bc/ |
| 5A/B | core/sharedmodel/Figure5AJobs.java; Figure5BJobs.java | experiments/merge_figure5a.py; plotting/figure5a/; plotting/figure5b/ |
| 6 | experiments/figure6.py | experiments/figure6_analysis.py; plotting/figure6/ |
| S4 | Figure 6 simulations | plotting/supplementary/plot_figure_s4.py |
| S5 | experiments/figureS5.py | same script with --plot-only |

Figures 2, 5A/B and 6 require authorized original clinical inputs for fresh simulation runs. The public Figure 6 plotting workflow uses archived scores and derived measurements rather than recomputing scores from original CT data.

## Data access and limitations

Original patient CT, segmentations, identifiers and restricted spatial inputs are excluded. Figure 6 and S4 use derived scalar clinical measurements and local case pairing indices. Removal of identifiers does not establish anonymity or permission to redistribute. Original clinical inputs are not provided by this repository; access must be arranged through the appropriate data custodians. Exact dependency versions and clean-machine simulation reproduction remain unverified.
