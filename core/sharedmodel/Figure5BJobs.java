package sharedmodel;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.GZIPOutputStream;

/** Figure 5B: 10 seeded runs per tissue location, spatial snapshots at 5% and 80% of target. */
public final class Figure5BJobs {
    static final int SIDE=30, TARGET=13500, EARLY=675, LATE=10800, MAX_DAYS=1000000;
    static final String HEADER="x,y,z,normal_density,tumor_population,mean_glycolysis,mean_angiogenesis";
    static final String MANIFEST="start,replicate,seed,early_day,early_occupied,late_day,late_occupied,reached_late";
    static int[] parse(String id) {
        int[] p=Figure5AJobs.parse(id);
        if(p[1]>10)throw new IllegalArgumentException("Figure 5B supports replicates 1-10: "+id);
        return p;
    }
    static void snapshot(SharedTumorModel m,Path folder,int day) throws IOException {
        Path target=folder.resolve(String.format(Locale.ROOT,"day_%06d.csv.gz",day));
        if(Files.exists(target))throw new IOException("Refusing to overwrite snapshot "+target);
        Path temp=Files.createTempFile(folder,"snapshot_",".tmp");
        try {
            try(BufferedWriter out=new BufferedWriter(new OutputStreamWriter(
                    new GZIPOutputStream(Files.newOutputStream(temp)),java.nio.charset.StandardCharsets.UTF_8))) {
                out.write(HEADER);out.newLine();
                for(int z=0;z<SIDE;z++)for(int y=0;y<SIDE;y++)for(int x=0;x<SIDE;x++){
                    int i=m.I(x,y,z);
                    int epi=m.GetEpithelialAt(i),endo=m.GetEndothelialAt(i);
                    long tumor=0,weightedA=0,weightedG=0;
                    for(int a=0;a<5;a++)for(int g=0;g<5;g++){
                        int n=m.GetTumorPhenotypeAt(i,a,g);
                        tumor+=n;weightedA+=(long)a*n;weightedG+=(long)g*n;
                    }
                    if(tumor==0 && epi==0 && endo==0)continue;
                    double normal=(epi+endo)/1000000.0;
                    out.write(x+","+y+","+z+","+normal+","+tumor+","+
                        (tumor>0?(double)weightedG/tumor:0.0)+","+
                        (tumor>0?(double)weightedA/tumor:0.0));
                    out.newLine();
                }
            }
            Files.move(temp,target,StandardCopyOption.ATOMIC_MOVE);
        } finally {Files.deleteIfExists(temp);}
    }
    static void run(Path output,double[] hu,String id,int maxDays) throws Exception {
        int[] p=parse(id);
        Path folder=output.resolve(id),manifest=folder.resolve("manifest.csv");
        if(Files.exists(manifest)){
            List<String> lines=Files.readAllLines(manifest);
            if(lines.size()!=2||!MANIFEST.equals(lines.get(0)))throw new IOException("Invalid manifest: "+manifest);
            String[] fields=lines.get(1).split(",");
            if(fields.length!=8||!fields[0].equals(p[0]==0?"high":"low")||
                Integer.parseInt(fields[1])!=p[1]||Long.parseLong(fields[2])!=Figure5AJobs.seed(p))
                throw new IOException("Mismatched manifest: "+manifest);
            for(int col : new int[]{3,5}){
                int day=Integer.parseInt(fields[col]);
                if(day>=0 && !Files.isRegularFile(folder.resolve(String.format(Locale.ROOT,"day_%06d.csv.gz",day))))
                    throw new IOException("Missing snapshot: "+id+" day "+day);
            }
            System.err.println("SKIP "+id+" completed");
            return;
        }
        if(Files.exists(folder))throw new IOException("Incomplete run directory; preserve and inspect before retry: "+folder);
        Files.createDirectories(folder);
        SharedTumorModel model=new SharedTumorModel(SIDE,false,false,0.001,Figure5AJobs.seed(p));
        model.SetupFromHU(hu);
        model.SeedTumor(15,p[0]==0?6:24,15,0,0,1000);
        int day=0,occupied=model.GetTumorOccupiedVoxels();
        int earlyDay=-1,earlyOccupied=0,lateDay=-1,lateOccupied=0;
        while(true){
            if(earlyDay<0 && occupied>=EARLY){
                snapshot(model,folder,day);
                earlyDay=day;earlyOccupied=occupied;
            }
            if(occupied>=LATE){
                if(day!=earlyDay)snapshot(model,folder,day);
                lateDay=day;lateOccupied=occupied;
                break;
            }
            if(day>=maxDays)break;
            model.Step();day++;occupied=model.GetTumorOccupiedVoxels();
        }
        String row=(p[0]==0?"high":"low")+","+p[1]+","+Figure5AJobs.seed(p)+
            ","+earlyDay+","+earlyOccupied+","+lateDay+","+lateOccupied+","+(lateDay>=0);
        Path tmp=Files.createTempFile(folder,"manifest_",".tmp");
        try{
            Files.writeString(tmp,MANIFEST+"\n"+row+"\n");
            Files.move(tmp,manifest,StandardCopyOption.ATOMIC_MOVE);
        }finally{Files.deleteIfExists(tmp);}
        System.err.println("DONE "+id+" day="+day+" occupied="+occupied);
    }
    public static void main(String[] args) throws Exception {
        if(args.length<4)throw new IllegalArgumentException("Usage: CT.csv output threads maxDays [job IDs...]");
        int requested=Integer.parseInt(args[2]),maxDays=Integer.parseInt(args[3]);
        int threads=requested==0?Runtime.getRuntime().availableProcessors():requested;
        if(threads<1||maxDays<1||maxDays>MAX_DAYS)throw new IllegalArgumentException("Invalid settings");
        List<String> ids=new ArrayList<>();
        if(args.length==4)for(int s=0;s<2;s++)for(int r=1;r<=10;r++)ids.add(s+"_"+r);
        else ids.addAll(Arrays.asList(args).subList(4,args.length));
        for(String id:ids)parse(id);
        double[] hu=Figure5AJobs.loadCrop(Path.of(args[0]));
        Path output=Path.of(args[1]);
        ExecutorService pool=Executors.newFixedThreadPool(Math.min(threads,ids.size()));
        CompletionService<String> completed=new ExecutorCompletionService<>(pool);
        System.err.println("Figure 5B: "+ids.size()+" jobs, "+Math.min(threads,ids.size())+" workers, thresholds="+EARLY+"/"+LATE);
        try{
            for(String id:ids)completed.submit(()->{run(output,hu,id,maxDays);return id;});
            for(int i=0;i<ids.size();i++)completed.take().get();
        }finally{pool.shutdownNow();}
        System.err.println("Figure 5B: all jobs complete");
    }
}
