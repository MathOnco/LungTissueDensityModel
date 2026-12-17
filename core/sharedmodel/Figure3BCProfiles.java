package sharedmodel;

import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Locale;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

/** Figure 3B/C: fixed-phenotype radial profiles measured from the tumor boundary. */
public final class Figure3BCProfiles {
    static void run(double density, int angiogenesis, int consumption, Path output,
                    int side, int target, int maxDays) throws Exception {
        SharedTumorModel model = new SharedTumorModel(side, false, false, 0.0);
        model.Setup(density, 0, 0);
        model.SeedTumor(side / 2, side / 2, side / 2, angiogenesis, consumption, 1000);
        int day = 0;
        while (model.GetTumorOccupiedVoxels() < target && day < maxDays) {
            model.Step();
            day++;
        }
        if (model.GetTumorOccupiedVoxels() < target)
            throw new IllegalStateException("Tumor did not reach target: density=" + density);
        // Six-connected voxel-shell depth: 0 outside, 1 at the tumor boundary.
        int volume = side * side * side;
        int[] depth = new int[volume];
        java.util.Arrays.fill(depth, 0);
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        int[][] dirs = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
        for (int z = 0; z < side; z++) for (int y = 0; y < side; y++)
            for (int x = 0; x < side; x++) {
                int index = (z * side + y) * side + x;
                if (model.GetTumorAt(model.I(x,y,z)) == 0) continue;
                boolean boundary = false;
                for (int[] d : dirs) {
                    int nx=x+d[0], ny=y+d[1], nz=z+d[2];
                    if (nx<0 || ny<0 || nz<0 || nx>=side || ny>=side || nz>=side ||
                        model.GetTumorAt(model.I(nx,ny,nz)) == 0) {
                        boundary=true;
                        break;
                    }
                }
                if (boundary) {
                    depth[index]=1;
                    queue.add(index);
                }
            }
        while (!queue.isEmpty()) {
            int index=queue.removeFirst();
            int x=index%side, y=(index/side)%side, z=index/(side*side);
            for (int[] d : dirs) {
                int nx=x+d[0], ny=y+d[1], nz=z+d[2];
                if (nx<0 || ny<0 || nz<0 || nx>=side || ny>=side || nz>=side) continue;
                int next=(nz*side+ny)*side+nx;
                if (depth[next]!=0 || model.GetTumorAt(model.I(nx,ny,nz))==0) continue;
                depth[next]=depth[index]+1;
                queue.add(next);
            }
        }
        double[][] sums = new double[9][4];
        int[] counts = new int[9];
        for (int z=0; z<side; z++) for (int y=0; y<side; y++)
            for (int x=0; x<side; x++) {
                int shell=depth[(z*side+y)*side+x];
                if (shell>8) continue;
                int i=model.I(x,y,z);
                sums[shell][0]+=model.GetTumorAt(i);
                sums[shell][1]+=model.GetEpithelialAt(i);
                sums[shell][2]+=model.GetEndothelialAt(i);
                sums[shell][3]+=model.GetGlucoseAt(i);
                counts[shell]++;
            }
        double epiBase=model.DensityToCells(density);
        double endoBase=model.EquilibriumEndo(density);
        double glucoseBase=model.EquilibriumGlucose();
        Files.createDirectories(output.getParent());
        try (PrintWriter out=new PrintWriter(Files.newBufferedWriter(output))) {
            out.println("depth_mm,tumor,epi,endo,glucose,voxels,days,density,angiogenesis,consumption");
            for (int shell=0; shell<=8; shell++) {
                if (counts[shell]==0) continue;
                out.printf(Locale.ROOT,"%d,%.9f,%.9f,%.9f,%.9f,%d,%d,%.1f,%d,%d%n",
                    shell,sums[shell][0]/counts[shell]/epiBase,
                    sums[shell][1]/counts[shell]/epiBase,
                    sums[shell][2]/counts[shell]/endoBase,
                    sums[shell][3]/counts[shell]/glucoseBase,
                    counts[shell],day,density,angiogenesis,consumption);
            }
        }
        System.out.printf(Locale.ROOT,"Figure 3 profile density %.1f phenotype (%d,%d): %d days%n",
                          density,angiogenesis,consumption,day);
    }
    public static void main(String[] args) throws Exception {
        Path folder=Path.of(args.length>0 ? args[0] : "resultsData/figure3BC");
        int side=args.length>1 ? Integer.parseInt(args[1]) : 30;
        int target=args.length>2 ? Integer.parseInt(args[2]) : 13500;
        int maxDays=args.length>3 ? Integer.parseInt(args[3]) : 50000;
        int repeats=args.length>4 ? Integer.parseInt(args[4]) : 4;
        if (repeats<1) throw new IllegalArgumentException("repeats must be positive");
        int threads=args.length>5 ? Integer.parseInt(args[5]) : Runtime.getRuntime().availableProcessors();
        if (threads<1) throw new IllegalArgumentException("threads must be positive");
        record Job(double density, int angiogenesis, int consumption, Path output) {}
        List<Job> jobs = new ArrayList<>();
        for (int repeat=1; repeat<=repeats; repeat++) {
            jobs.add(new Job(0.1,1,0,folder.resolve(String.format(Locale.ROOT,"figure3B_rep%02d.csv",repeat))));
            jobs.add(new Job(0.9,0,1,folder.resolve(String.format(Locale.ROOT,"figure3C_rep%02d.csv",repeat))));
        }
        List<Job> pending = new ArrayList<>();
        for (Job job : jobs) {
            if (Files.isRegularFile(job.output()) && Files.size(job.output()) > 0) {
                System.out.println("Skipping existing replicate: " + job.output());
            } else {
                pending.add(job);
            }
        }
        System.out.printf("Figure 3B/C: %d replicates, %d pending, %d workers%n",
                          jobs.size(), pending.size(), Math.min(threads, Math.max(1,pending.size())));
        if (pending.isEmpty()) return;
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(threads, pending.size()));
        CompletionService<Path> completed = new ExecutorCompletionService<>(pool);
        try {
            for (Job job : pending) completed.submit(() -> {
                run(job.density(), job.angiogenesis(), job.consumption(),
                    job.output(), side, target, maxDays);
                return job.output();
            });
            for (int i=0; i<pending.size(); i++) {
                Path finished = completed.take().get();
                System.out.printf("Figure 3B/C %d/%d completed: %s%n",
                                  i+1,pending.size(),finished);
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
