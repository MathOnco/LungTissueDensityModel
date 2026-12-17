package sharedmodel;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Distributed Figure 3A jobs, one atomic CSV per replicate. */
public final class Figure3AJobs {
    static final double[] DENSITIES = {0.1,0.2,0.3,0.5,0.7,0.9};
    static final Object LOCK = new Object();
    static int[] parse(String id) {
        String[] p = id.split("_");
        if (p.length != 4) throw new IllegalArgumentException("Invalid job: " + id);
        int[] v = new int[4];
        for (int i=0;i<4;i++) v[i]=Integer.parseInt(p[i]);
        if (v[0]<0||v[0]>=6||v[1]<0||v[1]>=5||v[2]<0||v[2]>=5||v[3]<1||v[3]>10)
            throw new IllegalArgumentException("Out-of-range job: " + id);
        if (!id.equals(v[0]+"_"+v[1]+"_"+v[2]+"_"+v[3]))
            throw new IllegalArgumentException("Noncanonical job: " + id);
        return v;
    }
    static void run(Path output, String id, int side, int target, int maxDays) throws Exception {
        int[] p=parse(id);
        boolean trajectory=output.getFileName().toString().equals("figure3A_growth_trajectories") || output.getFileName().toString().equals("figureS5");
        Path file=output.resolve(id+".csv");
        if (Files.exists(file)) {
            List<String> lines=Files.readAllLines(file);
            if (trajectory && lines.size()>1 && lines.get(0).equals("day,occupied_voxels,volume_voxels,tumor_cells")) return;
            if (lines.size()==2 && lines.get(0).equals("normal_density,angiogenesis_pheno,consumption_pheno,replicate,seed,days,occupied_voxels,reached_target")) {
                String[] v=lines.get(1).split(",",-1);
                if (v.length==8 && Integer.parseInt(v[3])==p[3] &&
                    Double.parseDouble(v[0])==DENSITIES[p[0]] &&
                    Integer.parseInt(v[1])==p[1] && Integer.parseInt(v[2])==p[2] &&
                    Long.parseLong(v[4])==3300000L+p[0]*250L+p[1]*50L+p[2]*10L+p[3])
                    return;
            }
            throw new IOException("Existing result invalid: "+file);
        }
        long seed=3300000L+p[0]*250L+p[1]*50L+p[2]*10L+p[3];
        SharedTumorModel model=new SharedTumorModel(side, false, false, 0.0,seed);
        if (trajectory) model.GLUC_DIFF_STEP=200;
        model.Setup(DENSITIES[p[0]],0,0);
        model.SeedTumor(side/2,side/2,side/2,p[1],p[2],1000);
        int occupied=model.GetTumorOccupiedVoxels(), day=0;
        StringBuilder history=new StringBuilder("day,occupied_voxels,volume_voxels,tumor_cells\n");
        if (trajectory) history.append(day).append(',').append(occupied).append(',').append(model.GetTumorVolume(1000)).append(',').append(model.GetTumorPop()).append('\n');
        while (occupied<target && day<maxDays) {
            model.Step();
            day++;
            occupied=model.GetTumorOccupiedVoxels();
            if (trajectory && (day%10==0 || occupied>=target || day==maxDays)) history.append(day).append(',').append(occupied).append(',').append(model.GetTumorVolume(1000)).append(',').append(model.GetTumorPop()).append('\n');
        }
        Files.createDirectories(output);
        String header="normal_density,angiogenesis_pheno,consumption_pheno,replicate,seed,days,occupied_voxels,reached_target";
        String row=String.format(Locale.ROOT,"%.1f,%d,%d,%d,%d,%d,%d,%s",
            DENSITIES[p[0]],p[1],p[2],p[3],seed,day,occupied,occupied>=target);
        Path tmp=output.resolve(id+".csv.tmp");
        Files.writeString(tmp,trajectory ? history.toString() : header+"\n"+row+"\n");
        Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);
    }
    public static void main(String[] args) throws Exception {
        if (args.length<5) throw new IllegalArgumentException("Usage: output side target maxDays threads [jobs...]");
        Path output=Path.of(args[0]);
        int side=Integer.parseInt(args[1]),target=Integer.parseInt(args[2]),
            maxDays=Integer.parseInt(args[3]),threads=Integer.parseInt(args[4]);
        if(threads==0)threads=Runtime.getRuntime().availableProcessors();
        if(side<2||target<1||target>(long)side*side*side||maxDays<1||threads<1)
            throw new IllegalArgumentException("Invalid simulation settings");
        ExecutorService pool=Executors.newFixedThreadPool(threads);
        CompletionService<String> completed=new ExecutorCompletionService<>(pool);
        try {
            if(args.length>5) {
                for(int i=5;i<args.length;i++) {
                    String id=args[i];
                    completed.submit(()->{run(output,id,side,target,maxDays);return id;});
                }
                for(int i=5;i<args.length;i++)System.out.println("DONE "+completed.take().get());
            } else {
                BufferedReader input=new BufferedReader(new InputStreamReader(System.in));
                String line;
                while((line=input.readLine())!=null) {
                    if(line.equals("STOP"))break;
                    if(!line.startsWith("JOB "))continue;
                    String id=line.substring(4).trim();
                    completed.submit(()->{
                        try {
                            run(output,id,side,target,maxDays);
                            synchronized(LOCK){System.out.println("DONE "+id);}
                        } catch(Throwable e) {
                            synchronized(LOCK){System.out.println("FAIL "+id+" "+e.toString().replace('\n',' '));}
                        }
                        return id;
                    });
                }
                pool.shutdown();
                pool.awaitTermination(Long.MAX_VALUE,TimeUnit.DAYS);
            }
        } finally {pool.shutdownNow();}
    }
}
