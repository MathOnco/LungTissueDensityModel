package sharedmodel;

import HAL.GridsAndAgents.*;
import HAL.Gui.*;
import HAL.Interfaces.DoubleToInt;
import HAL.Interfaces.Grid3D;
import HAL.Rand;
import HAL.Tools.FileIO;
import HAL.Tools.MultinomialCalc;
import HAL.Util;

import java.util.ArrayList;
import java.util.Arrays;

// Shared Java baseline ported from ATpopgrid/ATmodel/ATmodel.java.
// Historical density-to-cell mapping and AT endothelial division logic are retained
// pending explicit validation; do not treat this initial port as calibrated.
 public class SharedTumorModel implements Grid3D {
    final int xDim, yDim, zDim, length;
    PopulationGrid3D epi, endo;
    final PopulationGrid3D[][] tumor = new PopulationGrid3D[5][5];
    final int PHENOTYPES = 5;
    // Refreshed before endothelial updates; a zero-population phenotype contributes nothing.
    final boolean[] angiogenicPhenotypeActive = new boolean[25];
    Grid3Ddouble endoCaps;
    //endothelial carrying capacity
    Grid3Dint totals;
    //counts up all the cell types together
    PDEGrid3D gluc;
    MultinomialCalc calc;
    UIWindow win;
    UIGrid allVis;
    //will make visual a gif if you put allVis into gifmaker
    UIGridView visGluc, visEpi, visEndo, visTumor, visGlyco, visAngio;

    //population constants
    double GROWTH_RATE_TUMOR = 0.15;
    double GROWTH_RATE_EPI = 0.1;
    double GROWTH_RATE_ENDO = 0.1;
    double PROLIF_EXP = 1.0;
    double PROLIF_EXP_ENDO = 1.0;

    double EPI_DEATH_RATE = 0.00625;
    double ENDO_DEATH_RATE = 0.000435;
    double TUMOR_DEATH_RATE = 0.00625;

    double MOVE_RATE = 1E-6;
    double MIG_EXP = 2.0;


    // Per-trait, per-division probability of a one-step phenotype change.
    double MUT_PROB = 0.01;
    //pde constants
    double GLUC_DIFF_STEP = 200;
    double MAX_DIV_GLUC = 0.8;
    double MIN_DIV_GLUC_NORMAL = 0.5;
    double MIN_DIV_GLUC_TUMOR = 0.3;
    int PRE_STEPS_PDE = 1;
    double GLUC_PRODUCTION = 4.5e-9;
    double GLUC_CONSUMPTION = 1.85e-10;
    double DIFFUSION = 0.0005;
    double PDE_CUTOFF = 0.0001;
    int MAX_PDE_STEPS = 1000;
    int VIS_SCALE_FACTOR = 20;

    //carrying capacity
    int VOXEL_CAPACITY = 1000000;
    int ENDO_CAPACITY = 42000;
    int MAX_ENDO_CAPACITY= ENDO_CAPACITY*4;

    //pde params

    //visualization
    int EMPTY_COLOR = Util.BLUE;
    final boolean show, makeGif;

    // Phenotype axes: angiogenesis (a) and glycolysis (g), 0..4.
    // Angiogenesis factors 0,1,2,4,8; glucose factors 1,2,4,8,16.

    // Existing constructor retains its historical mutation probability.
    public SharedTumorModel(int sideLen, boolean makeGif, boolean show) {
        this(sideLen, makeGif, show, 0.01);
    }

    // Explicit mutation probability for evolutionary experiments.
    public SharedTumorModel(int sideLen, boolean makeGif, boolean show, double mutationProbability) {
        this(mutationProbability, sideLen, makeGif, show, new Rand());
    }

    /** Seeded constructor for reproducible independent parallel simulations. */
    public SharedTumorModel(int sideLen, boolean makeGif, boolean show, double mutationProbability, long seed) {
        this(mutationProbability, sideLen, makeGif, show, new Rand(seed));
    }

    private SharedTumorModel(double mutationProbability, int sideLen, boolean makeGif, boolean show, Rand rng) {
        if (!Double.isFinite(mutationProbability) || mutationProbability < 0 || mutationProbability > 1)
            throw new IllegalArgumentException("Invalid mutation probability");
        this.MUT_PROB = mutationProbability;
        this.show = show;
        this.makeGif = makeGif;
        xDim = sideLen;
        yDim = sideLen;
        zDim = sideLen;
        length = xDim * yDim * zDim;
        epi = new PopulationGrid3D(xDim, yDim, zDim);
        endo = new PopulationGrid3D(xDim, yDim, zDim);
        for (int a = 0; a < PHENOTYPES; a++)
            for (int g = 0; g < PHENOTYPES; g++)
                tumor[a][g] = new PopulationGrid3D(xDim, yDim, zDim);
        endoCaps = new Grid3Ddouble(xDim, yDim, zDim);
        totals = new Grid3Dint(xDim, yDim, zDim);
        gluc = new PDEGrid3D(xDim, yDim, zDim);
        calc = new MultinomialCalc(rng);
        if (makeGif || show) {
            boolean showTraits = show && !makeGif && MUT_PROB > 0;
            allVis = new UIGrid(xDim * (showTraits ? 3 : 2), yDim * 2, showTraits ? 12 : VIS_SCALE_FACTOR, 3, 1);
            if (show) {
                win = new UIWindow(showTraits ? "Top: glucose | endothelium | epithelium; Bottom: tumor density | glycolysis | angiogenesis" : "Tumor model", false, null);
                win.AddCol(0, allVis);
                win.RunGui();
            }
            visGluc = new UIGridView(allVis, xDim, yDim, 0, 0);
            visEndo = new UIGridView(allVis, xDim, yDim, xDim, 0);
            visEpi = new UIGridView(allVis, xDim, yDim, showTraits ? 2*xDim : 0, showTraits ? 0 : yDim);
            visTumor = new UIGridView(allVis, xDim, yDim, showTraits ? 0 : xDim, yDim);
            if (showTraits) {
                visGlyco = new UIGridView(allVis, xDim, yDim, xDim, yDim);
                visAngio = new UIGridView(allVis, xDim, yDim, 2*xDim, yDim);
            }
        }
    }

    //setup functions
    // Resource-only normal-tissue equilibrium, ignoring voxel carrying-capacity effects.
    // Endothelial cells are initialized at their birth/death equilibrium.
    double EquilibriumEndo(double density) {
        return density * ENDO_CAPACITY *
                (1.0 - ENDO_DEATH_RATE / ((1.0 - ENDO_DEATH_RATE) * GROWTH_RATE_ENDO));
    }

    double EquilibriumGlucose() {
        return MIN_DIV_GLUC_NORMAL +
                (MAX_DIV_GLUC - MIN_DIV_GLUC_NORMAL) *
                EPI_DEATH_RATE / ((1.0 - EPI_DEATH_RATE) * GROWTH_RATE_EPI);
    }

    int DensityToCells(double density) {
        double g = EquilibriumGlucose();
        double epiPerEndo = (GLUC_PRODUCTION / GLUC_CONSUMPTION) *
                (1.0 - g) * (0.5 + g) / g;
        return (int) Math.round(EquilibriumEndo(density) * epiPerEndo);
    }

    void SetupEndo(double density) {
        for (int i = 0; i < length; i++) {
            endoCaps.Set(i, density);
        }
        for (int i = 0; i < length; i++) {
            endo.Add(i, (int) Math.round(EquilibriumEndo(endoCaps.Get(i))));
        }
    }

    void SetupEpi(int margin) {
        for (int i = 0; i < length; i++) {
            epi.Add(i, DensityToCells(endoCaps.Get(i)));
        }
        if (margin >= 0) {
            //hollow out tumor margin
            for (int x = margin; x < xDim - margin; x++) {
                for (int y = margin; y < yDim - margin; y++) {
                    for (int z = margin; z < zDim - margin; z++) {
                        epi.Add(x, y, z, -DensityToCells(endoCaps.Get(x, y, z)));
                    }
                }
            }
        }
    }

    void SetupTumor(PopulationGrid3D pg, int pop, int margin) {
        for (int x = margin; x < xDim - margin; x++) {
            for (int y = margin; y < yDim - margin; y++) {
                for (int z = margin; z < zDim - margin; z++) {
                    pg.Add(x, y, z, pop);
                }
            }
        }

    }


    //birth death functions
    int CellDeath(int i, int pop, double randomProb) {
        double dieProb = randomProb;
        return calc.Binomial(pop, dieProb);
    }

    int CellDiv(int i, int pop, double maxProb, double maxGluc, double minGluc) {
        double glucProb = (gluc.Get(i) - minGluc) / (maxGluc - minGluc);
        double capProb = Math.pow(1.0 - totals.Get(i) * 1.0 / VOXEL_CAPACITY, PROLIF_EXP);
        double prob = Util.Bound(Math.min(glucProb, capProb), 0, 1);
        return calc.Binomial(pop, maxProb * prob);
    }

    void DivDeathMut(PopulationGrid3D pg, double randomProb, double maxDivProb, double maxGluc, double minGluc) {
        for (int i : pg) {
            int pop = pg.Get(i);
            int deadPop = CellDeath(i, pop, randomProb);
            int remainingPop = pop - deadPop;
            int divPop = 0;
            if (remainingPop > 0) {
                divPop = CellDiv(i, remainingPop, maxDivProb, maxGluc, minGluc);
            }
            pg.Add(i, divPop - deadPop);
        }
    }

    // Independent mutation of the two traits in newborn cells. Changes are
    // sampled from births, not the surviving parent population.
    void DivideTumorPhenotypes() {
        for (int a = 0; a < PHENOTYPES; a++) {
            for (int g = 0; g < PHENOTYPES; g++) {
                PopulationGrid3D pg = tumor[a][g];
                // Newly mutated cells remain pending until UpdateAll(), so an
                // empty committed population has no cells to divide this day.
                if (pg.Pop() == 0) continue;
                for (int i : pg) {
                    int pop = pg.Get(i);
                    int dead = CellDeath(i, pop, TUMOR_DEATH_RATE);
                    int survivors = pop - dead;
                    int born = survivors > 0
                            ? CellDiv(i, survivors, GROWTH_RATE_TUMOR, MAX_DIV_GLUC, MIN_DIV_GLUC_TUMOR)
                            : 0;
                    // Allocate each newborn independently across trait outcomes.
                    // The two mutation probabilities are independent, allowing
                    // simultaneous changes to both traits in the same daughter.
                    int noMutation = calc.Binomial(born, (1.0 - MUT_PROB) * (1.0 - MUT_PROB));
                    int aOnly = calc.Binomial(born - noMutation,
                            MUT_PROB * (1.0 - MUT_PROB) / (1.0 - (1.0 - MUT_PROB) * (1.0 - MUT_PROB)));
                    int gOnly = calc.Binomial(born - noMutation - aOnly,
                            1.0 - MUT_PROB);
                    int both = born - noMutation - aOnly - gOnly;
                    pg.Add(i, noMutation - dead);
                    AddMutants(i, a, g, aOnly, true, false);
                    AddMutants(i, a, g, gOnly, false, true);
                    AddMutants(i, a, g, both, true, true);
                }
            }
        }
    }

    void AddMutants(int i, int a, int g, int count, boolean mutateA, boolean mutateG) {
        if (count == 0) return;
        // Split +/- directions per cell, respecting trait boundaries.
        int aUp = mutateA ? (a == 0 ? count : a == PHENOTYPES - 1 ? 0 : calc.Binomial(count, 0.5)) : 0;
        int aDown = mutateA ? count - aUp : 0;
        for (int direction = 0; direction < (mutateA ? 2 : 1); direction++) {
            int n = mutateA ? (direction == 0 ? aUp : aDown) : count;
            if (n == 0) continue;
            int destA = mutateA ? a + (direction == 0 ? 1 : -1) : a;
            if (!mutateG) {
                tumor[destA][g].Add(i, n);
            } else {
                int up = g == 0 ? n : g == PHENOTYPES - 1 ? 0 : calc.Binomial(n, 0.5);
                if (up > 0) tumor[destA][g + 1].Add(i, up);
                if (n - up > 0) tumor[destA][g - 1].Add(i, n - up);
            }
        }
    }

    double CalcEndoCap(int i) {
        double angiogenic = 0.0;
        // Exact powers of two are fixed by the angiogenic phenotype.
        // Preserve the original summation order and arithmetic grouping.
        final double[] angiogenicFactors = {0.0, 1.0, 2.0, 4.0, 8.0};
        for (int a = 1; a < PHENOTYPES; a++)
            for (int g = 0; g < PHENOTYPES; g++)
                if (angiogenicPhenotypeActive[a * PHENOTYPES + g])
                    angiogenic += tumor[a][g].Get(i) * angiogenicFactors[a] / 33.0;
        return Math.min(endoCaps.Get(i) * ENDO_CAPACITY + angiogenic, MAX_ENDO_CAPACITY);
    }

    //special version of DivDeath for endothelial cells only
    void DivDeathEndo() {
        // Committed populations are unchanged until UpdateAll(), so these flags
        // are constant throughout this endothelial update phase.
        for (int a = 1; a < PHENOTYPES; a++)
            for (int g = 0; g < PHENOTYPES; g++)
                angiogenicPhenotypeActive[a * PHENOTYPES + g] = tumor[a][g].Pop() != 0;
        for (int i : endo) {
            long capStart = PROFILE ? System.nanoTime() : 0L;
            double cap=CalcEndoCap(i);
            long capEnd = PROFILE ? System.nanoTime() : 0L;
            int pop = endo.Get(i);
            int deadPop = CellDeath(i, pop, ENDO_DEATH_RATE);
            int remainingPop = pop - deadPop;
            long deathEnd = PROFILE ? System.nanoTime() : 0L;
            int divPop = 0;
            long probabilityEnd = deathEnd;
            long birthEnd = deathEnd;
            if (remainingPop > 0) {
                double epiCapProb = Math.pow(1.0 - endo.Get(i) / (cap), PROLIF_EXP_ENDO);
                double capProb = Math.pow(1.0 - totals.Get(i) * 1.0 / VOXEL_CAPACITY, PROLIF_EXP_ENDO);
                double birthProbability = GROWTH_RATE_ENDO * Util.Bound(Math.min(epiCapProb, capProb), 0, 1);
                probabilityEnd = PROFILE ? System.nanoTime() : 0L;
                divPop = calc.Binomial(remainingPop, birthProbability);
                birthEnd = PROFILE ? System.nanoTime() : 0L;
            }
            endo.Add(i, divPop - deadPop);
            if (PROFILE) {
                long addEnd = System.nanoTime();
                profileEndoCapNs += capEnd - capStart;
                profileEndoSamplingNs += addEnd - capEnd;
                profileEndoDeathNs += deathEnd - capEnd;
                profileEndoProbabilityNs += probabilityEnd - deathEnd;
                profileEndoBirthNs += birthEnd - probabilityEnd;
                profileEndoAddNs += addEnd - birthEnd;
            }
        }
    }

    //pde functions
    void Consumption(PDEGrid3D pde,PopulationGrid3D pg, double maxRate) {
        for (int i : pg) {
            pde.Add(i, -Util.MichaelisMenten(pde.Get(i), pg.Get(i) * maxRate, 0.5));
        }
    }

    double GlucStep() {
        Consumption(gluc,epi, GLUC_CONSUMPTION * GLUC_DIFF_STEP);
        // Glycolytic consumption multipliers are fixed by phenotype, not by voxel or timestep.
        // Avoid recomputing Math.pow during every glucose PDE iteration.
        final double[] glycolyticMultipliers = {1.0, 2.0, 4.0, 8.0, 16.0};
        for (int a = 0; a < PHENOTYPES; a++)
            for (int g = 0; g < PHENOTYPES; g++)
                Consumption(gluc, tumor[a][g], GLUC_CONSUMPTION * GLUC_DIFF_STEP * glycolyticMultipliers[g]);
        for (int i : endo) {
            gluc.Add(i, endo.Get(i) * GLUC_PRODUCTION * GLUC_DIFF_STEP * (1.0 - gluc.Get(i)));
        }
        gluc.Diffusion(DIFFUSION * GLUC_DIFF_STEP);
        double delta = gluc.MaxDelta();
        gluc.Update();
        return delta;
    }

    //loops until glucose is at steady state
    int GlucStepLoop() {
        for (int i = 0; i < MAX_PDE_STEPS; i++) {
            double delta = GlucStep();
            if (delta < PDE_CUTOFF) {
                return i;
            }
        }
        return MAX_PDE_STEPS;
    }
    // Equivalent multinomial law, but samples the total number of migrants first.
    // This changes RNG consumption and therefore individual stochastic trajectories.
    double MigrationProbability(int from, int to, double rate) {
        double density = (totals.Get(from) + totals.Get(to)) / (2.0 * VOXEL_CAPACITY);
        double available = Math.max(0.0, 1.0 - density);
        return rate * (MIG_EXP == 2.0 ? available * available : Math.pow(available, MIG_EXP));
    }

    void Migrate(PopulationGrid3D pg, double migRate) {
        // A grid with no committed cells cannot migrate. Pending births are
        // committed by UpdateAll() before this phase.
        if (pg.Pop() == 0) return;
        double migRateDiag = migRate / 6;
        int[] destinations = new int[18];
        double[] probabilities = new double[18];
        for (int i : pg) {
            int x = ItoX(i);
            int y = ItoY(i);
            int z = ItoZ(i);
            int count = 0;
            double totalProbability = 0.0;
            if (x + 1 < xDim) {
                double p = MigrationProbability(i, I(x + 1, y, z), migRate);
                destinations[count] = I(x + 1, y, z);
                probabilities[count++] = p;
                totalProbability += p;
            }
            if (x - 1 >= 0) {
                double p = MigrationProbability(i, I(x - 1, y, z), migRate);
                destinations[count] = I(x - 1, y, z);
                probabilities[count++] = p;
                totalProbability += p;
            }
            if (y + 1 < yDim) {
                double p = MigrationProbability(i, I(x, y + 1, z), migRate);
                destinations[count] = I(x, y + 1, z);
                probabilities[count++] = p;
                totalProbability += p;
            }
            if (y - 1 >= 0) {
                double p = MigrationProbability(i, I(x, y - 1, z), migRate);
                destinations[count] = I(x, y - 1, z);
                probabilities[count++] = p;
                totalProbability += p;
            }
            if (z + 1 < zDim) {
                double p = MigrationProbability(i, I(x, y, z + 1), migRate);
                destinations[count] = I(x, y, z + 1);
                probabilities[count++] = p;
                totalProbability += p;
            }
            if (z - 1 >= 0) {
                double p = MigrationProbability(i, I(x, y, z - 1), migRate);
                destinations[count] = I(x, y, z - 1);
                probabilities[count++] = p;
                totalProbability += p;
            }
            if (x + 1 < xDim && y + 1 < yDim) {
                double p = MigrationProbability(i, I(x + 1, y + 1, z), migRateDiag);
                destinations[count] = I(x + 1, y + 1, z);
                probabilities[count++] = p;
                totalProbability += p;
            }
            if (x + 1 < xDim && y - 1 >= 0) {
                double p = MigrationProbability(i, I(x + 1, y - 1, z), migRateDiag);
                destinations[count] = I(x + 1, y - 1, z);
                probabilities[count++] = p;
                totalProbability += p;
            }
            if (x + 1 < xDim && z + 1 < zDim) {
                double p = MigrationProbability(i, I(x + 1, y, z + 1), migRateDiag);
                destinations[count] = I(x + 1, y, z + 1);
                probabilities[count++] = p;
                totalProbability += p;
            }
            if (x + 1 < xDim && z - 1 >= 0) {
                double p = MigrationProbability(i, I(x + 1, y, z - 1), migRateDiag);
                destinations[count] = I(x + 1, y, z - 1);
                probabilities[count++] = p;
                totalProbability += p;
            }
            if (x - 1 >= 0 && y + 1 < yDim) {
                double p = MigrationProbability(i, I(x - 1, y + 1, z), migRateDiag);
                destinations[count] = I(x - 1, y + 1, z);
                probabilities[count++] = p;
                totalProbability += p;
            }
            if (x - 1 >= 0 && y - 1 >= 0) {
                double p = MigrationProbability(i, I(x - 1, y - 1, z), migRateDiag);
                destinations[count] = I(x - 1, y - 1, z);
                probabilities[count++] = p;
                totalProbability += p;
            }
            if (x - 1 >= 0 && z + 1 < zDim) {
                double p = MigrationProbability(i, I(x - 1, y, z + 1), migRateDiag);
                destinations[count] = I(x - 1, y, z + 1);
                probabilities[count++] = p;
                totalProbability += p;
            }
            if (x - 1 >= 0 && z - 1 >= 0) {
                double p = MigrationProbability(i, I(x - 1, y, z - 1), migRateDiag);
                destinations[count] = I(x - 1, y, z - 1);
                probabilities[count++] = p;
                totalProbability += p;
            }
            if (y + 1 < yDim && z + 1 < zDim) {
                double p = MigrationProbability(i, I(x, y + 1, z + 1), migRateDiag);
                destinations[count] = I(x, y + 1, z + 1);
                probabilities[count++] = p;
                totalProbability += p;
            }
            if (y + 1 < yDim && z - 1 >= 0) {
                double p = MigrationProbability(i, I(x, y + 1, z - 1), migRateDiag);
                destinations[count] = I(x, y + 1, z - 1);
                probabilities[count++] = p;
                totalProbability += p;
            }
            if (y - 1 >= 0 && z + 1 < zDim) {
                double p = MigrationProbability(i, I(x, y - 1, z + 1), migRateDiag);
                destinations[count] = I(x, y - 1, z + 1);
                probabilities[count++] = p;
                totalProbability += p;
            }
            if (y - 1 >= 0 && z - 1 >= 0) {
                double p = MigrationProbability(i, I(x, y - 1, z - 1), migRateDiag);
                destinations[count] = I(x, y - 1, z - 1);
                probabilities[count++] = p;
                totalProbability += p;
            }
            if (totalProbability <= 0.0) continue;
            if (totalProbability > 1.0) throw new IllegalStateException("Migration probability exceeds 1");
            int remaining = calc.Binomial(pg.Get(i), totalProbability);
            if (remaining == 0) continue;
            double probabilityRemaining = totalProbability;
            for (int j = 0; j < count && remaining > 0; j++) {
                double p = probabilities[j];
                if (p == 0.0) continue;
                int moved = (j == count - 1 || p >= probabilityRemaining)
                        ? remaining : calc.Binomial(remaining, p / probabilityRemaining);
                if (moved != 0) pg.Move(i, destinations[j], moved);
                remaining -= moved;
                probabilityRemaining -= p;
            }
        }
    }

    //draw functions
    void DrawPop(PopulationGrid3D pg, UIGrid vis, int max, DoubleToInt ColorFn, int emptyColor) {
        for (int x = 0; x < xDim; x++) {
            for (int y = 0; y < xDim; y++) {
                int pop = pg.Get(x, y, zDim / 2);
                if (pop > 0) {
                    vis.SetPix(x, y, ColorFn.DoubleToInt(pop * 1.0 / max));
                } else {
                    vis.SetPix(x, y, emptyColor);
                }
            }
        }
    }

    void Draw() {
        if (show || makeGif) {
            for (int x = 0; x < xDim; x++) {
                for (int y = 0; y < yDim; y++) {
                    visGluc.SetPix(x, y, Util.HeatMapJet(gluc.Get(x, y, zDim / 2)));
                }
            }
            DrawPop(epi, visEpi, VOXEL_CAPACITY, Util::GreyScale, EMPTY_COLOR);
            DrawPop(endo, visEndo, MAX_ENDO_CAPACITY, Util::GreyScale, EMPTY_COLOR);
            for (int x = 0; x < xDim; x++)
                for (int y = 0; y < yDim; y++) {
                    int i = I(x, y, zDim / 2);
                    int total = TumorAt(i);
                    visTumor.SetPix(x, y, Util.GreyScale(Math.min(1.0, total / (double) VOXEL_CAPACITY)));
                    if (visGlyco != null) {
                        long weightedA = 0, weightedG = 0;
                        for (int a = 0; a < PHENOTYPES; a++)
                            for (int g = 0; g < PHENOTYPES; g++) {
                                int n = tumor[a][g].Get(i);
                                weightedA += (long) a * n;
                                weightedG += (long) g * n;
                            }
                        visGlyco.SetPix(x, y, total == 0 ? EMPTY_COLOR : Util.GreyScale(weightedG / (4.0 * total)));
                        visAngio.SetPix(x, y, total == 0 ? EMPTY_COLOR : Util.GreyScale(weightedA / (4.0 * total)));
                    }
                }
        }
    }

    //step functions
    void UpdateAll() {
        epi.Update();
        endo.Update();
        for (int a = 0; a < PHENOTYPES; a++)
            for (int g = 0; g < PHENOTYPES; g++) tumor[a][g].Update();
        for (int i = 0; i < length; i++) {
            totals.Set(i, TumorAt(i) + epi.Get(i) + endo.Get(i));
        }
    }

    int TumorAt(int i) {
        int total = 0;
        for (int a = 0; a < PHENOTYPES; a++)
            for (int g = 0; g < PHENOTYPES; g++) total += tumor[a][g].Get(i);
        return total;
    }

    public void Setup(double density, int initialTumor, int tumorMargin) {
        SetupEndo(density);
        SetupEpi(-1);
        SetupTumor(tumor[0][0], initialTumor, tumorMargin);
        UpdateAll();
        gluc.SetAll(EquilibriumGlucose());
        gluc.Update();
        for (int i = 0; i < PRE_STEPS_PDE; i++) {
            GlucStepLoop();
        }
    }

    /** Initialize heterogeneous normal tissue from the historical HU-to-density mapping. */
    public void SetupFromHU(double[] hu) {
        if (hu.length != length) throw new IllegalArgumentException("HU volume size mismatch");
        // Historical input is ordered z, then y, then x (x changes fastest).
        // HAL's Grid3D indexing differs, so map source coordinates explicitly.
        for (int z = 0; z < zDim; z++) for (int y = 0; y < yDim; y++) for (int x = 0; x < xDim; x++) {
            int sourceIndex = (z * yDim + y) * xDim + x;
            int i = I(x, y, z);
            double density = Math.max(0.0, Math.min(1.0, (hu[sourceIndex] + 1000.0) / 1100.0));
            endoCaps.Set(i, density);
            endo.Add(i, (int) Math.round(EquilibriumEndo(density)));
            epi.Add(i, DensityToCells(density));
        }
        UpdateAll();
        gluc.SetAll(EquilibriumGlucose());
        gluc.Update();
        for (int i = 0; i < PRE_STEPS_PDE; i++) GlucStepLoop();
    }

    /**
     * Initialize a segmented patient CT with the manuscript's 3-mm surrounding
     * mean baseline. Inputs are HU and segmentation in z/y/x order (x fastest).
     * A positive mask value marks tumor. Each voxel represents 1 mm^3.
     * The excess CT-derived density inside the mask is assigned to one tumor
     * phenotype; no additional tumor cells are introduced by the setup.
     */
    public void SetupPatient(double[] hu, boolean[] mask, int angiogenesis, int glycolysis) {
        SetupPatient(hu, mask, angiogenesis, glycolysis, false);
    }

    /** Case 0 replaces normal epithelium within the mask with malignant cells at CT density. */
    public void SetupPatient(double[] hu, boolean[] mask, int angiogenesis, int glycolysis, boolean caseZero) {
        SetupPatient(hu, mask, angiogenesis, glycolysis, caseZero, false);
    }

    /** Expected endothelial fixed point under existing birth/death and voxel occupancy rules. */
    int PatientEndoEquilibrium(double normalDensity, int tumorCells, int epithelialCells, int angiogenesis) {
        double[] factors = {0.0, 1.0, 2.0, 4.0, 8.0};
        double cap = Math.min(normalDensity * ENDO_CAPACITY + tumorCells * factors[angiogenesis] / 33.0,
                              MAX_ENDO_CAPACITY);
        if (cap <= 0) return 0;
        double required = ENDO_DEATH_RATE / ((1.0 - ENDO_DEATH_RATE) * GROWTH_RATE_ENDO);
        int lo = 0, hi = (int)Math.ceil(Math.min(cap, Math.max(0, VOXEL_CAPACITY - tumorCells - epithelialCells)));
        while (lo < hi) {
            int mid = lo + (hi - lo + 1) / 2;
            double endoFraction = 1.0 - mid / cap;
            double occupancyFraction = 1.0 - (tumorCells + epithelialCells + mid) / (double)VOXEL_CAPACITY;
            if (Math.min(endoFraction, occupancyFraction) >= required) lo = mid;
            else hi = mid - 1;
        }
        return lo;
    }

    /** Partition CT-derived tumor cellularity using the existing endothelial carrying capacity. */
    int PatientEndoAtCapacity(double normalDensity, int ctCells, int angiogenesis) {
        double[] factors = {0.0, 1.0, 2.0, 4.0, 8.0};
        double factor = factors[angiogenesis] / 33.0;
        double baseline = normalDensity * ENDO_CAPACITY;
        // Solve E = min(MAX_ENDO_CAPACITY, baseline + factor * (ctCells - E)).
        double endoCells = Math.min(MAX_ENDO_CAPACITY,
                                    (baseline + factor * ctCells) / (1.0 + factor));
        return (int)Math.max(0, Math.min(ctCells, Math.round(endoCells)));
    }

    /** Optional established-tumor endothelial equilibrium, applied only inside the mask. */
    public void SetupPatient(double[] hu, boolean[] mask, int angiogenesis, int glycolysis,
                             boolean caseZero, boolean equilibriumEndothelium) {
        SetupPatient(hu, mask, angiogenesis, glycolysis, caseZero, equilibriumEndothelium, false);
    }

    public void SetupPatient(double[] hu, boolean[] mask, int angiogenesis, int glycolysis,
                             boolean caseZero, boolean equilibriumEndothelium, boolean baselineEndothelium) {
        SetupPatient(hu, mask, angiogenesis, glycolysis, caseZero, equilibriumEndothelium, baselineEndothelium, false);
    }

    public void SetupPatient(double[] hu, boolean[] mask, int angiogenesis, int glycolysis,
                             boolean caseZero, boolean equilibriumEndothelium, boolean baselineEndothelium, boolean epi50) {
        SetupPatient(hu, mask, angiogenesis, glycolysis, caseZero, equilibriumEndothelium, baselineEndothelium, epi50, false);
    }

    public void SetupPatient(double[] hu, boolean[] mask, int angiogenesis, int glycolysis,
                             boolean caseZero, boolean equilibriumEndothelium, boolean baselineEndothelium, boolean epi50, boolean localCtEndothelium) {
        if (epi50 && (!caseZero || equilibriumEndothelium || baselineEndothelium))
            throw new IllegalArgumentException("Invalid epi50 initialization flags");
        if (baselineEndothelium && (!caseZero || equilibriumEndothelium))
            throw new IllegalArgumentException("Baseline partition requires case zero without endothelial equilibrium variant");
        if (hu.length != length || mask.length != length)
            throw new IllegalArgumentException("Patient volume size mismatch");
        if (angiogenesis < 0 || angiogenesis >= PHENOTYPES ||
                glycolysis < 0 || glycolysis >= PHENOTYPES)
            throw new IllegalArgumentException("Invalid phenotype");
        double[] density = new double[length];
        boolean[] segmented = new boolean[length];
        for (int z = 0; z < zDim; z++) for (int y = 0; y < yDim; y++) for (int x = 0; x < xDim; x++) {
            int src = (z * yDim + y) * xDim + x;
            int dst = I(x, y, z);
            if (!Double.isFinite(hu[src])) throw new IllegalArgumentException("Nonfinite HU");
            density[dst] = Math.max(0.0, Math.min(1.0, (hu[src] + 1000.0) / 1100.0));
            segmented[dst] = mask[src];
        }
        // Non-tumor voxels within Euclidean distance <= 3 mm of any
        // segmented voxel; each surrounding voxel contributes exactly once.
        double sum = 0.0;
        double epithelialSum = 0.0;
        int count = 0;
        for (int z = 0; z < zDim; z++) for (int y = 0; y < yDim; y++) for (int x = 0; x < xDim; x++) {
            int i = I(x, y, z);
            if (segmented[i]) continue;
            boolean near = false;
            for (int dz = -3; dz <= 3 && !near; dz++)
                for (int dy = -3; dy <= 3 && !near; dy++)
                    for (int dx = -3; dx <= 3; dx++) {
                        if (dx*dx + dy*dy + dz*dz > 9) continue;
                        int xx=x+dx, yy=y+dy, zz=z+dz;
                        if (xx>=0 && xx<xDim && yy>=0 && yy<yDim && zz>=0 && zz<zDim &&
                                segmented[I(xx,yy,zz)]) { near=true; break; }
                    }
            if (near) { sum += density[i]; if (epi50) epithelialSum += DensityToCells(density[i]); count++; }
        }
        if (count == 0) throw new IllegalArgumentException("No normal tissue within 3 mm of tumor");
        double baseline = sum / count;
        PopulationGrid3D target = tumor[angiogenesis][glycolysis];
        for (int i=0; i<length; i++) {
            double normal = segmented[i] ? Math.min(density[i],baseline) : density[i];
            double malignant = segmented[i] ? (caseZero ? density[i] : Math.max(0.0,density[i]-normal)) : 0.0;
            // Carrying capacity follows the normal component, not tumor density.
            endoCaps.Set(i,normal);
            int epithelialCells = segmented[i] && caseZero ? 0 : DensityToCells(normal);
            int tumorCells = (int)Math.round(malignant*VOXEL_CAPACITY);
            int endothelialCells;
            if (epi50 && segmented[i]) {
                endothelialCells = (int)Math.round(EquilibriumEndo(density[i]));
                epithelialCells = (int)Math.round(Math.min(DensityToCells(density[i]), 0.5 * epithelialSum / count));
                tumorCells = Math.max(0, tumorCells - epithelialCells - endothelialCells);
            } else if (baselineEndothelium && segmented[i]) {
                endothelialCells = (int)Math.max(0, Math.min(tumorCells, Math.round(EquilibriumEndo(normal))));
                tumorCells -= endothelialCells;
            } else if (equilibriumEndothelium && segmented[i] && caseZero) {
                // CT density represents the combined malignant and endothelial population.
                endothelialCells = PatientEndoAtCapacity(normal,tumorCells,angiogenesis);
                tumorCells -= endothelialCells;
            } else if (equilibriumEndothelium && segmented[i]) {
                endothelialCells = PatientEndoEquilibrium(normal,tumorCells,epithelialCells,angiogenesis);
            } else {
                endothelialCells = (int)Math.round(EquilibriumEndo(localCtEndothelium ? density[i] : normal));
            }
            endo.Add(i,endothelialCells);
            epi.Add(i,epithelialCells);
            if (tumorCells>0) target.Add(i,tumorCells);
        }
        UpdateAll();
        gluc.SetAll(EquilibriumGlucose());
        gluc.Update();
        for (int i=0; i<PRE_STEPS_PDE; i++) GlucStepLoop();
    }

    /** Patient-fitting rates are probabilities per simulated day. */
    public void SetPatientRates(double divisionRate, double movementRate) {
        if (!Double.isFinite(divisionRate) || divisionRate < 0 || divisionRate > 1 ||
                !Double.isFinite(movementRate) || movementRate < 0 || movementRate > 1)
            throw new IllegalArgumentException("Invalid patient rates");
        GROWTH_RATE_TUMOR = divisionRate;
        MOVE_RATE = movementRate;
    }

    /** Number of 1-mm voxels with more than threshold malignant cells. */
    public int GetTumorVolume(int threshold) {
        int n = 0;
        for (int i=0; i<length; i++) if (TumorAt(i)>threshold) n++;
        return n;
    }

    /** Normalized total cellular density, including epithelial/endothelial cells. */
    public double GetTotalDensityAt(int i) {
        return (TumorAt(i) + epi.Get(i) + endo.Get(i)) / (double)VOXEL_CAPACITY;
    }

    /** Remove both normal cell types in a sphere, matching the historical wound. */
    public void ApplyWound(double radius) {
        int cx = xDim / 2, cy = yDim / 2, cz = zDim / 2;
        for (int z = 0; z < zDim; z++) for (int y = 0; y < yDim; y++) for (int x = 0; x < xDim; x++) {
            double dx = x - cx, dy = y - cy, dz = z - cz;
            if (dx * dx + dy * dy + dz * dz <= radius * radius) {
                int i = I(x, y, z);
                epi.Add(i, -epi.Get(i));
                endo.Add(i, -endo.Get(i));
            }
        }
        UpdateAll();
        GlucStepLoop();
    }

    /** Seed a tumor population at one voxel after normal tissue initialization. */
    public void SeedTumor(int x, int y, int z, int angiogenesis, int glycolysis, int cells) {
        if (angiogenesis < 0 || angiogenesis >= PHENOTYPES ||
                glycolysis < 0 || glycolysis >= PHENOTYPES || cells <= 0)
            throw new IllegalArgumentException("Invalid tumor phenotype or cell count");
        tumor[angiogenesis][glycolysis].Add(x, y, z, cells);
        UpdateAll();
        GlucStepLoop();
    }

    /** Per-voxel tumor phenotype count; read-only snapshot accessor. */
    public int GetTumorPhenotypeAt(int i, int angiogenesis, int glycolysis) {
        return tumor[angiogenesis][glycolysis].Get(i);
    }

    public int GetTumorAt(int i) { return TumorAt(i); }
    public int GetEpithelialAt(int i) { return epi.Get(i); }
    public int GetEndothelialAt(int i) { return endo.Get(i); }
    public double GetGlucoseAt(int i) { return gluc.Get(i); }

    // Enable with -Dsharedmodel.profile=true. Each model instance reports separately.
    private static final boolean PROFILE = Boolean.getBoolean("sharedmodel.profile");
    private static final int PROFILE_INTERVAL = Math.max(1, Integer.getInteger("sharedmodel.profileInterval", 100));
    private long profileSteps = 0;
    private long profileCellNs = 0, profileMigrationNs = 0, profilePdeNs = 0;
    private long profileEpiNs = 0, profileTumorNs = 0, profileEndoNs = 0, profileCellUpdateNs = 0, profileMigrationUpdateNs = 0;
    private long profileEndoCapNs = 0, profileEndoSamplingNs = 0;
    private long profileEndoDeathNs = 0, profileEndoProbabilityNs = 0, profileEndoBirthNs = 0, profileEndoAddNs = 0;
    private long profilePdeIterations = 0;

    /** Print accumulated phase timings; safe to call at the end of a short benchmark. */
    public void PrintProfile() {
        if (!PROFILE || profileSteps == 0) return;
        double seconds = 1.0e-9;
        long totalNs = profileCellNs + profileMigrationNs + profilePdeNs;
        System.out.printf(java.util.Locale.ROOT,
                "[SharedModel profile] steps=%d cell=%.3fs migration=%.3fs glucose=%.3fs " +
                "measured=%.3fs avgPdeIters=%.1f secondsPerStep=%.4f%n",
                profileSteps, profileCellNs * seconds, profileMigrationNs * seconds,
                profilePdeNs * seconds, totalNs * seconds,
                (double) profilePdeIterations / profileSteps,
                totalNs * seconds / profileSteps);
        System.out.printf(java.util.Locale.ROOT,
                "[SharedModel cell detail] epi=%.3fs tumor=%.3fs endo=%.3fs " +
                "cellUpdate=%.3fs migrationUpdate=%.3fs%n",
                profileEpiNs * seconds, profileTumorNs * seconds, profileEndoNs * seconds,
                profileCellUpdateNs * seconds, profileMigrationUpdateNs * seconds);
        System.out.printf(java.util.Locale.ROOT,
                "[SharedModel endo detail] capacity=%.3fs samplingAndUpdates=%.3fs%n",
                profileEndoCapNs * seconds, profileEndoSamplingNs * seconds);
        System.out.printf(java.util.Locale.ROOT,
                "[SharedModel endo operations] death=%.3fs probability=%.3fs birthSampling=%.3fs add=%.3fs%n",
                profileEndoDeathNs * seconds, profileEndoProbabilityNs * seconds,
                profileEndoBirthNs * seconds, profileEndoAddNs * seconds);
    }

    public void Step() {
        long t0 = PROFILE ? System.nanoTime() : 0L;
        DivDeathMut(epi, EPI_DEATH_RATE, GROWTH_RATE_EPI, MAX_DIV_GLUC, MIN_DIV_GLUC_NORMAL);
        long tEpi = PROFILE ? System.nanoTime() : 0L;
        DivideTumorPhenotypes();
        long tTumor = PROFILE ? System.nanoTime() : 0L;
        DivDeathEndo();
        long tEndo = PROFILE ? System.nanoTime() : 0L;
        UpdateAll();
        long t1 = PROFILE ? System.nanoTime() : 0L;
        Migrate(epi, MOVE_RATE);
        Migrate(endo, MOVE_RATE);
        for (int a = 0; a < PHENOTYPES; a++)
            for (int g = 0; g < PHENOTYPES; g++) Migrate(tumor[a][g], MOVE_RATE);
        long tMigration = PROFILE ? System.nanoTime() : 0L;
        UpdateAll();
        long t2 = PROFILE ? System.nanoTime() : 0L;
        lastGlucoseIterations = GlucStepLoop();
        long t3 = PROFILE ? System.nanoTime() : 0L;
        Draw();
        if (PROFILE) {
            profileSteps++;
            profileCellNs += t1 - t0;
            profileEpiNs += tEpi - t0;
            profileTumorNs += tTumor - tEpi;
            profileEndoNs += tEndo - tTumor;
            profileCellUpdateNs += t1 - tEndo;
            profileMigrationUpdateNs += t2 - tMigration;
            profileMigrationNs += t2 - t1;
            profilePdeNs += t3 - t2;
            profilePdeIterations += lastGlucoseIterations;
            if (profileSteps % PROFILE_INTERVAL == 0) PrintProfile();
        }
    }

    public long GetEpithelialPop() { return epi.Pop(); }
    public long GetEndothelialPop() { return endo.Pop(); }
    public double GetMeanGlucose() {
        double sum = 0;
        for (int i = 0; i < length; i++) sum += gluc.Get(i);
        return sum / length;
    }
    public int GetLastGlucoseIterations() { return lastGlucoseIterations; }
    int lastGlucoseIterations = 0;

    public long GetPhenotypePop(int angiogenesis, int glycolysis) {
        return tumor[angiogenesis][glycolysis].Pop();
    }

    /** Count voxels containing at least one tumor cell (one voxel = 1 mm^3). */
    public int GetTumorOccupiedVoxels() {
        int occupied = 0;
        for (int i = 0; i < length; i++) if (TumorAt(i) > 0) occupied++;
        return occupied;
    }

    public long GetTumorPop() {
        long total = 0;
        for (int a = 0; a < PHENOTYPES; a++)
            for (int g = 0; g < PHENOTYPES; g++) total += tumor[a][g].Pop();
        return total;
    }

    @Override
    public int Xdim() {
        return xDim;
    }

    @Override
    public int Ydim() {
        return yDim;
    }

    @Override
    public int Zdim() {
        return zDim;
    }

    @Override
    public int Length() {
        return length;
    }

    @Override
    public boolean IsWrapX() {
        return false;
    }

    @Override
    public boolean IsWrapY() {
        return false;
    }

    @Override
    public boolean IsWrapZ() {
        return false;
    }
}

