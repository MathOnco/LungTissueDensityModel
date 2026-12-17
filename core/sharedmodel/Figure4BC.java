package sharedmodel;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.ZipOutputStream;

/** Figure 4BC: phenotype-count time series and final spatial output. */
public final class Figure4BC {
    static final Object OUTPUT_LOCK = new Object();
    static final String HEADER = "day,angiogenesis,glycolysis,cell_count\n";
    static void sample(StringBuilder csv, SharedTumorModel model, int day) {
        for (int a=0;a<5;a++) for(int g=0;g<5;g++)
            csv.append(day).append(',').append(a).append(',').append(g).append(',')
               .append(model.GetPhenotypePop(a,g)).append('\n');
    }
    static void run(Path root, String id, int side, int days, int target, int interval, int initial) throws Exception {
        String[] parts=id.split("_");
        if(parts.length!=3) throw new IllegalArgumentException("Invalid job ID: "+id);
        int di=Integer.parseInt(parts[0]), mi=Integer.parseInt(parts[1]), rep=Integer.parseInt(parts[2]);
        if(di<0||di>4||mi<0||mi>2||rep<1||rep>10) throw new IllegalArgumentException("Invalid job ID: "+id);
        double density=0.1+di*0.2;
        double mutation=new double[]{0.001,0.01,0.1}[mi];
        long seed=450000L+di*3000L+mi*100L+rep;
        Path dir=root.resolve(id);
        Path series=dir.resolve("phenotypes.csv"), summary=dir.resolve("summary.csv"), output=dir.resolve("spatial.npz");
        if(Files.isRegularFile(series)&&Files.size(series)>HEADER.length()&&Files.isRegularFile(summary)&&Files.size(summary)>0&&Files.isRegularFile(output)&&Files.size(output)>0) return;
        Files.createDirectories(dir);
        SharedTumorModel model=new SharedTumorModel(side,false,false,mutation,seed);
        model.Setup(density,0,0);
        model.SeedTumor(side/2,side/2,side/2,0,0,initial);
        StringBuilder csv=new StringBuilder(HEADER);
        int day=0;
        sample(csv,model,day);
        while(day<days&&model.GetTumorOccupiedVoxels()<target) {
            model.Step();day++;
            if(day%interval==0) sample(csv,model,day);
        }
        if(day%interval!=0) sample(csv,model,day);
        int n=side*side*side;
        int[] total=new int[n];
        float[] angio=new float[n], glyco=new float[n];
        // Store C-order [x,y,z] arrays, explicitly mapping from HAL's indexing.
        for(int x=0;x<side;x++)for(int y=0;y<side;y++)for(int z=0;z<side;z++){
            int i=model.I(x,y,z), k=(x*side+y)*side+z;
            int tumor=0;long weightedA=0,weightedG=0;
            for(int a=0;a<5;a++)for(int g=0;g<5;g++){
                int p=model.tumor[a][g].Get(i);
                tumor+=p;weightedA+=(long)a*p;weightedG+=(long)g*p;
            }
            total[k]=model.GetEpithelialAt(i)+model.GetEndothelialAt(i)+tumor;
            angio[k]=tumor==0?Float.NaN:(float)((double)weightedA/tumor);
            glyco[k]=tumor==0?Float.NaN:(float)((double)weightedG/tumor);
        }
        Path tmp=dir.resolve("spatial.npz.tmp");
        try(ZipOutputStream zip=new ZipOutputStream(Files.newOutputStream(tmp))){
            Figure4Batch.npy(zip,"total_population",side,"<i4",Figure4Batch.ints(total));
            Figure4Batch.npy(zip,"mean_angiogenesis",side,"<f4",Figure4Batch.floats(angio));
            Figure4Batch.npy(zip,"mean_glycolysis",side,"<f4",Figure4Batch.floats(glyco));
        }
        Files.move(tmp,output,StandardCopyOption.REPLACE_EXISTING);
        String info="job_id,density,mutation_probability,replicate,seed,days,occupied_voxels,reached_target,tumor_population,sampling_interval,initial_cells\n"+
            String.format(Locale.ROOT,"%s,%.1f,%.8g,%d,%d,%d,%d,%s,%d,%d,%d%n",
                id,density,mutation,rep,seed,day,model.GetTumorOccupiedVoxels(),
                model.GetTumorOccupiedVoxels()>=target,model.GetTumorPop(),interval,initial);
        tmp=dir.resolve("phenotypes.csv.tmp");
        Files.writeString(tmp,csv.toString());
        Files.move(tmp,series,StandardCopyOption.REPLACE_EXISTING);
        tmp=dir.resolve("summary.csv.tmp");
        Files.writeString(tmp,info);
        Files.move(tmp,summary,StandardCopyOption.REPLACE_EXISTING);
    }
    public static void main(String[] args) throws Exception {
        if(args.length<7) throw new IllegalArgumentException("Usage: outputDir threads side maxDays target sampleInterval initialCells [jobIDs...]");
        boolean smoke = args[0].equals("--smoke");
        Path root=Path.of(smoke ? "resultsData/figure4BC" : args[0]);
        int threads=Integer.parseInt(args[1]); if(threads==0)threads=Runtime.getRuntime().availableProcessors();
        int side=Integer.parseInt(args[2]), days=Integer.parseInt(args[3]), target=Integer.parseInt(args[4]);
        int interval=Integer.parseInt(args[5]), initial=Integer.parseInt(args[6]);
        if(threads<1||side<2||days<1||target<1||target>side*side*side||interval<1||initial<1)throw new IllegalArgumentException("Invalid settings");
        final int fside=side, fdays=days, ftarget=target, finterval=interval, finitial=initial;
        ExecutorService pool=Executors.newFixedThreadPool(threads);
        CompletionService<String> done=new ExecutorCompletionService<>(pool);
        int outstanding=0;
        try {
            if(args.length>7) {
                for(int i=7;i<args.length;i++) {
                    final String id=args[i];done.submit(()->{run(root,id,fside,fdays,ftarget,finterval,finitial);return id;});outstanding++;
                }
                for(int i=0;i<outstanding;i++)System.out.println("DONE "+done.take().get());
            } else {
                // Persistent worker protocol: READY per free slot; DONE or FAIL after each task.
                BufferedReader input=new BufferedReader(new InputStreamReader(System.in));
                final java.util.concurrent.atomic.AtomicInteger active=new java.util.concurrent.atomic.AtomicInteger();
                for(int i=0;i<threads;i++)System.out.println("READY");
                String line;
                while((line=input.readLine())!=null) {
                    if(line.equals("STOP"))break;
                    if(!line.startsWith("JOB "))continue;
                    final String id=line.substring(4).trim();
                    active.incrementAndGet();
                    done.submit(()->{
                        try {if (!smoke) run(root,id,fside,fdays,ftarget,finterval,finitial);synchronized(OUTPUT_LOCK){System.out.println("DONE "+id);}}
                        catch(Throwable e){synchronized(OUTPUT_LOCK){System.out.println("FAIL "+id+" "+e.toString().replace('\n',' '));}}
                        finally {active.decrementAndGet();}
                        return id;
                    });
                }
                pool.shutdown();
                pool.awaitTermination(Long.MAX_VALUE,TimeUnit.DAYS);
            }
        } finally {pool.shutdownNow();}
    }
}
