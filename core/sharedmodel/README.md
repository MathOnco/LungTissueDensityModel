# Shared NSCLC Java core — implementation in progress

`SharedTumorModel.java` is a Java port rooted in the historical AT population-grid implementation, now extended with the NSCLC 5×5 phenotype structure. **It is not yet a complete or validated replacement for the historical NSCLC implementation.**

Implemented in source:
- Epithelial and endothelial populations, plus 25 tumor populations indexed by angiogenic trait 0–4 and glycolytic trait 0–4.
- Per-trait one-step mutation during division (default 0.01 per trait per daughter); independent traits and boundary-aware direction selection.
- Glycolytic glucose-consumption multipliers 1, 2, 4, 8, 16.
- Angiogenic endothelial capacity contributions 0, 1, 2, 4, 8 times 1/33 per tumor cell, capped at 4× baseline endothelial capacity.
- Density-limited proliferation and 18-neighbor migration; explicit glucose diffusion, Michaelis–Menten consumption and endothelial production to steady state.
- Shared defaults: tumor growth 0.15/day, endothelial death 0.00625/day, glucose PDE step 300 seconds; death/division/mutation before movement before PDE.

**Blocking gaps before this can be called the full NSCLC model:**
1. Compile and run smoke tests; source is not yet compiled or executed.
2. Validate the phenotype mutation sampling against the historical Kotlin transition semantics.
3. Verify endothelial capacity dynamics and the timing of angiogenesis updates relative to proliferation.
4. Verify density-to-cell mapping, normal-tissue homeostasis and spatially varying patient density initialization. Current `Setup` only takes a uniform density.
5. Verify tumor seeding geometry, movement probabilities, boundary behavior and stochastic reproducibility.
6. Validate PDE stability/convergence at 300 seconds and ensure glucose steady-state matches historical NSCLC.
7. Add experiment-facing parameterization for fitted NSCLC cases, patient geometry and outputs.
8. Quantitatively compare simulated outcomes against historical NSCLC and AT results.

Original Kotlin and AT Java code remain unchanged. Do not use this implementation for paper results before validation.
