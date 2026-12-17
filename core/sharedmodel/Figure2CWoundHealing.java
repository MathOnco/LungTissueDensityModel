package sharedmodel;

import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

/** Reproduce Figure 2C from the historical 29^3 CT-derived volume. */
public final class Figure2CWoundHealing {
    /** Save numerical 3D snapshots; slice selection is handled independently in Python. */
    private static void saveSnapshot(SharedTumorModel model, double[] hu, int side, int day, Path dir) throws Exception {
        Files.createDirectories(dir);
        Path file = dir.resolve(String.format(java.util.Locale.ROOT, "day_%05d.csv", day));
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(file))) {
            out.println("x,y,z,hu,epithelial_cells,endothelial_cells,glucose");
            for (int slice = 0; slice < side; slice++) for (int y = 0; y < side; y++) for (int x = 0; x < side; x++) {
                int i = model.I(x, y, slice);
                int sourceIndex = (slice * side + y) * side + x; // Historical CT file order.
                out.printf(java.util.Locale.ROOT, "%d,%d,%d,%.8f,%d,%d,%.10f%n",
                    x, y, slice, hu[sourceIndex], model.GetEpithelialAt(i),
                    model.GetEndothelialAt(i), model.GetGlucoseAt(i));
            }
        }
    }

    public static void main(String[] args) throws Exception {
        Path input = Path.of(args.length > 0 ? args[0] : "patientData/example.txt");
        Path output = Path.of(args.length > 1 ? args[1] : "resultsData/figure2C/wound_healing.csv");
        int days = args.length > 2 ? Integer.parseInt(args[2]) : 605;
        boolean stopAtRegion90 = args.length > 3 && Boolean.parseBoolean(args[3]);
        Path snapshotDir = args.length > 4 ? Path.of(args[4]) : null;
        String[] fields = Files.readString(input).trim().split("[,\\s]+");
        int z = (int) Double.parseDouble(fields[0]);
        int y = (int) Double.parseDouble(fields[1]);
        int x = (int) Double.parseDouble(fields[2]);
        if (x != y || y != z) throw new IllegalArgumentException("Shared model currently requires cubic CT volume");
        int n = x * y * z;
        if (fields.length < 3 + n) throw new IllegalArgumentException("Incomplete HU volume");
        double[] hu = new double[n];
        for (int i = 0; i < n; i++) hu[i] = Double.parseDouble(fields[i + 3]);
        SharedTumorModel model = new SharedTumorModel(x, false, false);
        model.SetupFromHU(hu);
        long initialEpi = model.GetEpithelialPop(), initialEndo = model.GetEndothelialPop();
        int center = model.I(x / 2, y / 2, z / 2);
        int initialCenterEpi = model.GetEpithelialAt(center);
        int initialCenterEndo = model.GetEndothelialAt(center);
        // The wound mask matches SharedTumorModel.ApplyWound(2.5) exactly.
        boolean[] wound = new boolean[n];
        long initialWoundEpi = 0, initialWoundEndo = 0;
        int woundVoxels = 0;
        for (int zz = 0; zz < z; zz++) for (int yy = 0; yy < y; yy++) for (int xx = 0; xx < x; xx++) {
            double dx = xx - x / 2, dy = yy - y / 2, dz = zz - z / 2;
            if (dx * dx + dy * dy + dz * dz <= 2.5 * 2.5) {
                int i = model.I(xx, yy, zz);
                wound[i] = true;
                woundVoxels++;
                initialWoundEpi += model.GetEpithelialAt(i);
                initialWoundEndo += model.GetEndothelialAt(i);
            }
        }
        if (stopAtRegion90 && (initialWoundEpi <= 0 || initialWoundEndo <= 0))
            throw new IllegalStateException("Cannot define 90% wound recovery with zero initial population");
        model.ApplyWound(2.5);
        Files.createDirectories(output.getParent());
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(output))) {
            out.println("day,epithelial_cells,endothelial_cells,mean_glucose,epithelial_fraction_of_intact,endothelial_fraction_of_intact,center_epithelial_cells,center_endothelial_cells,center_glucose,wound_epithelial_cells,wound_endothelial_cells,wound_epithelial_recovery,wound_endothelial_recovery");
            for (int day = 0; day <= days; day++) {
                long woundEpi = 0, woundEndo = 0;
                for (int i = 0; i < n; i++) if (wound[i]) {
                    woundEpi += model.GetEpithelialAt(i);
                    woundEndo += model.GetEndothelialAt(i);
                }
                double epiRecovery = woundEpi / (double) initialWoundEpi;
                double endoRecovery = woundEndo / (double) initialWoundEndo;
                boolean healed = stopAtRegion90 && epiRecovery >= 0.9 && endoRecovery >= 0.9;
                if (snapshotDir != null && (day % 300 == 0 || healed))
                    saveSnapshot(model, hu, x, day, snapshotDir);
                if (day % 5 == 0 || day == days || healed) {
                    out.printf(java.util.Locale.ROOT, "%d,%d,%d,%.9f,%.9f,%.9f,%d,%d,%.9f,%d,%d,%.9f,%.9f%n",
                        day, model.GetEpithelialPop(), model.GetEndothelialPop(), model.GetMeanGlucose(),
                        model.GetEpithelialPop() / (double) initialEpi,
                        model.GetEndothelialPop() / (double) initialEndo,
                        model.GetEpithelialAt(center), model.GetEndothelialAt(center), model.GetGlucoseAt(center),
                        woundEpi, woundEndo, epiRecovery, endoRecovery);
                }
                if (healed) {
                    System.out.printf("Wound recovered to >=90%% for both populations at day %d (epi=%.3f, endo=%.3f, voxels=%d)%n", day, epiRecovery, endoRecovery, woundVoxels);
                    return;
                }
                if (day == days && stopAtRegion90)
                    System.out.printf("Wound did not reach 90%% recovery within %d days (epi=%.3f, endo=%.3f)%n", days, epiRecovery, endoRecovery);
                if (day < days) model.Step();
                if (day % 25 == 0) System.out.printf("Figure 2C day %d/%d%n", day, days);
            }
        }
    }
}
