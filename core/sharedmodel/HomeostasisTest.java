package sharedmodel;

import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;

/** Tumor-free tissue homeostasis diagnostic; CSV columns are explicitly labeled. */
public final class HomeostasisTest {
    private static void progress(int completed, int total, double density, int day) {
        int percent = (int) (100L * completed / total);
        int filled = percent / 5;
        String bar = "#".repeat(filled) + "-".repeat(20 - filled);
        System.out.printf(java.util.Locale.ROOT,
                "Progress [%s] %3d%% (%d/%d days; density %.1f, day %d)%n",
                bar, percent, completed, total, density, day);
        System.out.flush();
    }

    public static void main(String[] args) throws Exception {
        String output = args.length > 0 ? args[0] : "resultsData/homeostasis/homeostasis.csv";
        int days = args.length > 1 ? Integer.parseInt(args[1]) : 365;
        int side = args.length > 2 ? Integer.parseInt(args[2]) : 8;
        Path file = Path.of(output);
        if (file.getParent() != null) Files.createDirectories(file.getParent());
        int totalSteps = 10 * days;
        int completed = 0;
        int nextPercent = 0;
        progress(0, Math.max(1, totalSteps), 0.1, 0);
        nextPercent = 5;
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(file))) {
            out.println("input_density,day,epithelial_cells,endothelial_cells,tumor_cells,epithelial_ratio,endothelial_ratio,mean_glucose,glucose_iterations");
            for (int densityStep = 1; densityStep <= 10; densityStep++) {
                double density = densityStep / 10.0;
                SharedTumorModel model = new SharedTumorModel(side, false, false);
                model.Setup(density, 0, 0);
                long epi0 = model.GetEpithelialPop(), endo0 = model.GetEndothelialPop();
                for (int day = 0; day <= days; day++) {
                    if (day % 5 == 0 || day == days) {
                        out.printf(java.util.Locale.ROOT,
                            "%.3f,%d,%d,%d,%d,%.8f,%.8f,%.8f,%d%n",
                            density, day, model.GetEpithelialPop(), model.GetEndothelialPop(),
                            model.GetTumorPop(), model.GetEpithelialPop() / (double) epi0,
                            model.GetEndothelialPop() / (double) endo0,
                            model.GetMeanGlucose(), model.GetLastGlucoseIterations());
                    }
                    if (day < days) {
                        model.Step();
                        completed++;
                        if (totalSteps > 0 && 100L * completed >= (long) nextPercent * totalSteps) {
                            progress(completed, totalSteps, density, day + 1);
                            nextPercent += 5;
                        }
                    }
                }
                System.out.printf(java.util.Locale.ROOT,
                    "density %.2f: epithelial %.4f, endothelial %.4f, glucose %.4f%n",
                    density, model.GetEpithelialPop() / (double) epi0,
                    model.GetEndothelialPop() / (double) endo0, model.GetMeanGlucose());
            }
        }
    }
}
