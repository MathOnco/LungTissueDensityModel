package sharedmodel;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Figure 5A: two tissue locations, 40 seeded replicates each, shared model. */
public final class Figure5AJobs {
    static final int SIDE=30, TARGET=13500, MAX_DAYS=1000000;
    static final String HEADER;
    static {
        StringBuilder h=new StringBuilder("start,replicate,seed,stopping_day,occupied_voxels,reached_target,total_tumor_population");
        for(int a=0;a<5;a++)for(int g=0;g<5;g++)h.append(",a").append(a).append("_g").append(g);
        HEADER=h.toString();
    }
    static int[] parse(String id) {
        String[] p=id.split("_",-1);
        if(p.length!=2)throw new IllegalArgumentException("Invalid job ID: "+id);
        int start=Integer.parseInt(p[0]),rep=Integer.parseInt(p[1]);
        if(start<0||start>1||rep<1||rep>40||!id.equals(start+"_"+rep))
            throw new IllegalArgumentException("Out of range job: "+id);
        return new int[]{start,rep};
    }
    static long seed(int[] p){return 5500000L+p[0]*100L+p[1];}
    /** Original Kotlin LoadLungRaw reads CSV in z,x,y order, not z,y,x. */
    static double[] loadCrop(Path csv) throws IOException {
        String input=Files.readString(csv);
        String[] tokens=input.split(",");
        if(tokens.length<3)throw new IOException("Missing CT dimensions");
        int nz=Integer.parseInt(tokens[0].trim()),nx=Integer.parseInt(tokens[1].trim()),
            ny=Integer.parseInt(tokens[2].trim());
        if(nx<58||ny<30||nz<83)throw new IOException("CT too small for historical crop");
        int expected=Math.multiplyExact(Math.multiplyExact(nz,nx),ny);
        if(tokens.length<expected+3)throw new IOException("Truncated CT input");
        double[] hu=new double[SIDE*SIDE*SIDE];
        for(int z=0;z<SIDE;z++)for(int x=0;x<SIDE;x++)for(int y=0;y<SIDE;y++){
            int source=3+((z+53)*nx+(x+28))*ny+y;
            int destination=(z*SIDE+y)*SIDE+x; // SetupFromHU expects z,y,x
            hu[destination]=Double.parseDouble(tokens[source].trim());
        }
        return hu;
    }
    static boolean valid(Path file,String id) throws IOException {
        if(!Files.exists(file))return false;
        List<String> lines=Files.readAllLines(file);
        int[] p=parse(id);
        if(lines.size()!=2||!HEADER.equals(lines.get(0)))throw new IOException("Invalid result header: "+file);
        String[] v=lines.get(1).split(",",-1);
        if(v.length!=32||!v[0].equals(p[0]==0?"high":"low")||
            Integer.parseInt(v[1])!=p[1]||Long.parseLong(v[2])!=seed(p))
            throw new IOException("Invalid result metadata: "+file);
        long total=0;
        for(int i=7;i<32;i++){long n=Long.parseLong(v[i]);if(n<0)throw new IOException("Negative phenotype count");total+=n;}
        if(total!=Long.parseLong(v[6]))throw new IOException("Population sum mismatch: "+file);
        return true;
    }
    static void run(Path output,double[] hu,String id,int maxDays) throws Exception {
        int[] p=parse(id);
        Path file=output.resolve(id+".csv");
        if(valid(file,id))return;
        SharedTumorModel model=new SharedTumorModel(SIDE,false,false,0.001,seed(p));
        model.SetupFromHU(hu);
        model.SeedTumor(15,p[0]==0?6:24,15,0,0,1000);
        int day=0,occupied=model.GetTumorOccupiedVoxels();
        while(occupied<=TARGET&&day<maxDays){
            model.Step();day++;occupied=model.GetTumorOccupiedVoxels();
        }
        long total=0;
        StringBuilder row=new StringBuilder((p[0]==0?"high":"low")+","+p[1]+","+seed(p)+","+day+","+occupied+","+(occupied>TARGET));
        long[] counts=new long[25];
        for(int a=0;a<5;a++)for(int g=0;g<5;g++){
            counts[a*5+g]=model.GetPhenotypePop(a,g);total+=counts[a*5+g];
        }
        row.append(",").append(total);
        for(long count:counts)row.append(",").append(count);
        Files.createDirectories(output);
        Path tmp=Files.createTempFile(output,id+"_",".tmp");
        try {
            Files.writeString(tmp,HEADER+"\n"+row+"\n");
            Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE);
        } finally {Files.deleteIfExists(tmp);}
    }
    public static void main(String[] args) throws Exception {
        if(args.length<4)throw new IllegalArgumentException("Usage: CT.csv output threads maxDays [job IDs...]");
        double[] hu=loadCrop(Path.of(args[0]));
        Path output=Path.of(args[1]);
        int threads=Integer.parseInt(args[2]),maxDays=Integer.parseInt(args[3]);
        if(threads==0)threads=Runtime.getRuntime().availableProcessors();
        if(threads<1||maxDays<1||maxDays>MAX_DAYS)throw new IllegalArgumentException("Invalid run settings");
        ExecutorService pool=Executors.newFixedThreadPool(threads);
        CompletionService<String> done=new ExecutorCompletionService<>(pool);
        try {
            if(args.length>4) {
                for(int i=4;i<args.length;i++){
                    String id=args[i];done.submit(()->{run(output,hu,id,maxDays);return id;});
                }
                for(int i=4;i<args.length;i++)System.out.println("DONE "+done.take().get());
            } else {
                BufferedReader in=new BufferedReader(new InputStreamReader(System.in));
                String line;
                while((line=in.readLine())!=null){
                    if(line.equals("STOP"))break;
                    if(!line.startsWith("JOB "))continue;
                    String id=line.substring(4).trim();
                    done.submit(()->{
                        try{run(output,hu,id,maxDays);synchronized(Figure5AJobs.class){System.out.println("DONE "+id);}}
                        catch(Throwable e){synchronized(Figure5AJobs.class){System.out.println("FAIL "+id+" "+e.toString().replace('\n',' '));}}
                        return id;
                    });
                }
                pool.shutdown();pool.awaitTermination(Long.MAX_VALUE,TimeUnit.DAYS);
            }
        } finally {pool.shutdownNow();}
    }
}
