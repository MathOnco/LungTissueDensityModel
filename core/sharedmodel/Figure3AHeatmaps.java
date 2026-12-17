package sharedmodel;

import java.io.PrintWriter;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.Set;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.*;

/** Independent Figure 3A phenotype/density sweep; no model state is shared across threads. */
public final class Figure3AHeatmaps {
    record Case(int densityIndex, double density, int angiogenesis, int consumption, int replicate) {}
    record Result(Case parameters, int days, int occupiedVoxels, boolean reached) {}

    private static Result simulate(Case c, int side, int target, int maxDays) {
        SharedTumorModel model = new SharedTumorModel(side, false, false, 0.0, 3300000L + c.densityIndex() * 250L + c.angiogenesis() * 50L + c.consumption() * 10L + c.replicate());
        model.Setup(c.density(), 0, 0);
        model.SeedTumor(side / 2, side / 2, side / 2, c.angiogenesis(), c.consumption(), 1000);
        int occupied = model.GetTumorOccupiedVoxels();
        int day = 0;
        while (occupied < target && day < maxDays) {
            model.Step();
            day++;
            occupied = model.GetTumorOccupiedVoxels();
        }
        return new Result(c, day, occupied, occupied >= target);
    }

    public static void main(String[] args) throws Exception {
        Path output = Path.of(args.length > 0 ? args[0] : "resultsData/figure3A/heatmap.csv");
        int side = args.length > 1 ? Integer.parseInt(args[1]) : 30;
        int target = args.length > 2 ? Integer.parseInt(args[2]) : 13500;
        int maxDays = args.length > 3 ? Integer.parseInt(args[3]) : 50000;
        int threads = args.length > 4 ? Integer.parseInt(args[4]) : Runtime.getRuntime().availableProcessors();
        if (side < 2 || target < 1 || target > side * side * side || maxDays < 1 || threads < 1)
            throw new IllegalArgumentException("Invalid grid, target, day limit or thread count");
        int maxCases = args.length > 5 ? Integer.parseInt(args[5]) : 1500;
        if (maxCases < 1 || maxCases > 1500) throw new IllegalArgumentException("maxCases must be 1..1500");
        double[] densities = {0.1, 0.2, 0.3, 0.5, 0.7, 0.9};
        List<Case> cases = new ArrayList<>();
        for (int di = 0; di < densities.length; di++)
            for (int angiogenesis = 0; angiogenesis < 5; angiogenesis++)
                for (int consumption = 0; consumption < 5; consumption++)
                    for (int replicate = 1; replicate <= 10; replicate++)
                        cases.add(new Case(di, densities[di], angiogenesis, consumption, replicate));
        cases = new ArrayList<>(cases.subList(0, maxCases));
        System.out.printf("Figure 3A: %d simulations, %d threads, %d target occupied voxels%n",
            cases.size(), threads, target);
        if (output.getParent() != null) Files.createDirectories(output.getParent());
        String header = "normal_density,angiogenesis_pheno,consumption_pheno,replicate,seed,days,occupied_voxels,reached_target";
        Set<Case> completed = new HashSet<>();
        if (Files.exists(output) && Files.size(output) > 0) {
            List<String> lines = Files.readAllLines(output);
            if (!lines.get(0).equals(header))
                throw new IllegalArgumentException("Existing heatmap CSV has an incompatible header: " + output);
            for (int i = 1; i < lines.size(); i++) {
                String[] fields = lines.get(i).split(",", -1);
                if (fields.length != 8) throw new IllegalArgumentException("Malformed CSV row " + (i + 1));
                double density = Double.parseDouble(fields[0]);
                int di = -1;
                for (int k = 0; k < densities.length; k++) if (Math.abs(densities[k] - density) < 1e-9) di = k;
                if (di < 0) throw new IllegalArgumentException("Invalid density on row " + (i + 1));
                Case c = new Case(di, density, Integer.parseInt(fields[1]),
                        Integer.parseInt(fields[2]), Integer.parseInt(fields[3]));
                long expectedSeed = 3300000L + di * 250L + c.angiogenesis() * 50L + c.consumption() * 10L + c.replicate();
                if (Long.parseLong(fields[4]) != expectedSeed) throw new IllegalArgumentException("Seed mismatch on row " + (i + 1));
                if (!completed.add(c)) throw new IllegalArgumentException("Duplicate case: " + c);
            }
        }
        List<Case> pending = new ArrayList<>();
        for (Case c : cases) if (!completed.contains(c)) pending.add(c);
        System.out.printf("Figure 3A: %d already complete, %d remaining%n",
                cases.size() - pending.size(), pending.size());
        if (pending.isEmpty()) return;
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(threads, pending.size()));
        CompletionService<Result> finished = new ExecutorCompletionService<>(pool);
        try {
            for (Case c : pending)
                finished.submit(() -> simulate(c, side, target, maxDays));
            // Append each completed case immediately, so interruption does not
            // discard successful simulations or require repeating them.
            try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(output,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND))) {
                if (Files.size(output) == 0) out.println(header);
                for (int i = 0; i < pending.size(); i++) {
                    Result result = finished.take().get();
                    out.printf(Locale.ROOT, "%.1f,%d,%d,%d,%d,%d,%d,%s%n",
                            result.parameters().density(), result.parameters().angiogenesis(),
                            result.parameters().consumption(), result.parameters().replicate(),
                            3300000L + result.parameters().densityIndex() * 250L + result.parameters().angiogenesis() * 50L + result.parameters().consumption() * 10L + result.parameters().replicate(),
                            result.days(), result.occupiedVoxels(), result.reached());
                    out.flush();
                    if (out.checkError()) throw new java.io.IOException("Failed writing heatmap CSV");
                    System.out.printf("Figure 3A %d/%d: density %.1f, phenotype (%d,%d), replicate %d, day %d, reached=%s%n",
                            i + 1, pending.size(), result.parameters().density(),
                            result.parameters().angiogenesis(), result.parameters().consumption(), result.parameters().replicate(),
                            result.days(), result.reached());
                }
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
