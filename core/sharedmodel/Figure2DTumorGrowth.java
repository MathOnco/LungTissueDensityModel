package sharedmodel;

import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;

/** Figure 2D: 1,000 phenotype (1,1) tumor cells at the center, grown 1500 days. */
public final class Figure2DTumorGrowth {
    static void snapshot(SharedTumorModel model, int side, int day, Path dir) throws Exception {
        Files.createDirectories(dir);
        Path file = dir.resolve(String.format(java.util.Locale.ROOT, "day_%05d.csv", day));
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(file))) {
            out.println("x,y,z,glucose,epithelial_cells,endothelial_cells,tumor_cells");
            for (int z = 0; z < side; z++) for (int y = 0; y < side; y++)
                for (int x = 0; x < side; x++) {
                    int i = model.I(x, y, z);
                    out.printf(java.util.Locale.ROOT, "%d,%d,%d,%.10f,%d,%d,%d%n",
                        x, y, z, model.GetGlucoseAt(i), model.GetEpithelialAt(i),
                        model.GetEndothelialAt(i), model.GetTumorAt(i));
                }
        }
    }

    public static void main(String[] args) throws Exception {
        Path input = Path.of(args.length > 0 ? args[0] : "patientData/example.txt");
        Path output = Path.of(args.length > 1 ? args[1] : "resultsData/figure2D/tumor_growth.csv");
        int days = args.length > 2 ? Integer.parseInt(args[2]) : 1500;
        Path snapshots = Path.of(args.length > 3 ? args[3] : "resultsData/figure2D");
        String[] fields = Files.readString(input).trim().split("[,\\s]+");
        int zDim = (int) Double.parseDouble(fields[0]);
        int yDim = (int) Double.parseDouble(fields[1]);
        int xDim = (int) Double.parseDouble(fields[2]);
        if (xDim != yDim || yDim != zDim)
            throw new IllegalArgumentException("Expected cubic CT volume");
        int n = xDim * yDim * zDim;
        if (fields.length < n + 3) throw new IllegalArgumentException("Incomplete CT volume");
        double[] hu = new double[n];
        for (int i = 0; i < n; i++) hu[i] = Double.parseDouble(fields[i + 3]);

        SharedTumorModel model = new SharedTumorModel(xDim, false, false, 0.0);
        model.SetupFromHU(hu);
        int angiogenesis = args.length > 4 ? Integer.parseInt(args[4]) : 1;
        int consumption = args.length > 5 ? Integer.parseInt(args[5]) : 1;
        model.SeedTumor(xDim / 2, yDim / 2, zDim / 2, angiogenesis, consumption, 1000);
        Files.createDirectories(output.getParent());
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(output))) {
            out.println("day,tumor_cells,epithelial_cells,endothelial_cells,mean_glucose");
            for (int day = 0; day <= days; day++) {
                if (day % 300 == 0 || day == days) snapshot(model, xDim, day, snapshots);
                if (day % 5 == 0 || day == days)
                    out.printf(java.util.Locale.ROOT, "%d,%d,%d,%d,%.9f%n", day,
                        model.GetTumorPop(), model.GetEpithelialPop(), model.GetEndothelialPop(),
                        model.GetMeanGlucose());
                if (day == days) break;
                model.Step();
                if (day % 25 == 0) System.out.printf("Figure 2D day %d/%d%n", day, days);
            }
        }
        System.out.printf("Figure 2D completed: day %d, tumor cells %d%n", days, model.GetTumorPop());
    }
}
