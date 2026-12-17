# NSCLC whole-tumor model

Supporting code for *The impact of normal tissue density on the evolution of glycolytic and angiogenic phenotypes in a 3D whole-tumor model of lung cancer*.

## Watch the model live

Install JDK 25 and Gradle 9.3+ and run from the repository root:

```sh
gradle watchTumor "-PexperimentArgs=0.0@@0.5"
gradle watchTumor "-PexperimentArgs=0.01@@0.5"
```

The first command shows a fixed-phenotype tumor; the second enables evolution. The fixed example starts at phenotype (1,1) to illustrate vascular changes; the evolving example starts at (0,0), as in Figure 4. Both use synthetic tissue of density 0.5, 1,000 initial tumor cells, and the same random seed. The fixed example displays glucose, endothelial density, epithelial density and tumor density. The evolving example adds separate maps of cell-count-weighted mean glycolysis and angiogenesis phenotype indices (black = 0, white = 4, blue = no tumor). All maps show the central cross-section. Stop the Gradle process with Ctrl+C if you want to end the example early. No patient inputs or archived results are needed or modified. Published batch experiments remain headless.

## Reproduce figures from archived results

From the repository root, install Python 3.11 and dependencies:

```sh
conda create --prefix ./.venv python=3.11 -y
conda activate ./.venv
python -m pip install numpy matplotlib seaborn scipy pillow pymupdf pyvista
```

Install Nimbus Sans Regular from https://github.com/ArtifexSoftware/urw-base35-fonts and set LUNG_HELVETICA_FONT to the absolute font path.

```sh
bash pipelines/reproduce_figures_3_5.sh
bash pipelines/reproduce_figure6.sh
python experiments/figureS5.py --plot-only
```

Figures 3, 4, 5A, 6, S4 and S5 are rendered from saved numerical outputs. Figures 2 and 5B are excluded from public reproduction because of their dependence on patient-derived spatial data. Their simulation, rendering and assembly code is retained for transparency; neither the underlying spatial arrays nor the rendered images are distributed. Figure 1 is static artwork.

| Figure | Archived inputs |
|---|---|
| 3 | resultsData/figure3A_dt200 and figure3BC_fixed |
| 4 | resultsData/figure4BC_seed1000 |
| 5A | resultsData/figure5A_dt200/jobs |
| 2 and 5B | Withheld patient-derived spatial data and images |
| 6 and S4 | resultsData/figure6_analysis_old_endo_death |
| S5 | resultsData/figureS5 |

Figure 4 records 20-day simulation sampling and uses 100-day plotting intervals. Figure 6 uses the final endothelial death rate 0.000435; the historical directory suffix old_endo_death denotes this published configuration. The 28,125 sweep outputs use local case indices.

## Simulation source

Original Java model and experiment entry points are in core/HAL, core/sharedmodel and experiments. New simulations require JDK 25 and Gradle 9.3+, and authorized clinical inputs where applicable. The optional generate_figure_data.py adapter is not simulation-tested; it defaults to dry run. Figure reproduction was tested from archived inputs, not newly rerun simulations. Cluster-specific orchestration is omitted.

## Data access and limitations

Original patient CT, segmentations, identifiers and restricted spatial inputs are excluded. Figure 6 and S4 use derived scalar clinical measurements and local case pairing indices. Removal of identifiers does not establish anonymity or permission to redistribute. Confirm institutional and data-use authorization before public release, including permissions for static artwork. Exact dependency versions and clean-machine simulation reproduction remain unverified.
