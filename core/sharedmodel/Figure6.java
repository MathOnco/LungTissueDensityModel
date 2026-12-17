package sharedmodel;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Figure 6 patient sweep. Results contain raw stopping days and layer densities only. */
public final class Figure6 {
    static final int MAX_DAYS=730, TUMOR_THRESHOLD=1000;
    static final double[] DIV={-2,-1.75,-1.5,-1.25,-1,-0.75};
    static final double[] MOVE={-5,-4.5,-4,-3.5,-3};
    static final Object OUTPUT_LOCK=new Object();
    record Case(String patient, String tumor, int year, String basename) {}

    static List<Case> cases(Path csv) throws IOException {
        List<Case> cases=new ArrayList<>();
        try (BufferedReader in=Files.newBufferedReader(csv)) {
            String line=in.readLine();
            if(line==null || !line.startsWith("path,")) throw new IOException("Unexpected patientRows header");
            while((line=in.readLine())!=null) {
                if(line.isBlank())continue;
                String[] p=line.split(",",-1);
                if(p.length<8)throw new IOException("Malformed patient row: "+line);
                int year=Integer.parseInt(p[4]);
                int radius=Integer.parseInt(p[5]);
                if(radius>=29)continue; // Three large tumors excluded in revised manuscript
                if(year!=1 && year!=2)throw new IOException("Unsupported one-year interval: "+year);
                cases.add(new Case(p[2],p[3],year,p[2]+"_"+p[3]));
            }
        }
        return cases;
    }

    static String job(int caseIndex,int a,int g,int d,int m) {
        return caseIndex+"_"+a+"_"+g+"_"+d+"_"+m;
    }

    static int[] parse(String id,int caseCount) {
        String[] parts=id.split("_");
        if(parts.length!=5)throw new IllegalArgumentException("Invalid job ID: "+id);
        int[] p=new int[5];
        for(int i=0;i<5;i++)p[i]=Integer.parseInt(parts[i]);
        if(p[0]<0||p[0]>=caseCount)throw new IllegalArgumentException("Unknown case: "+id);
        for(int i=1;i<5;i++)if(p[i]<0||p[i]>(i==3?5:4))throw new IllegalArgumentException("Invalid parameter index: "+id);
        return p;
    }

    static String[] allJobs(int cases) {
        String[] ids=new String[cases*625];
        int k=0;
        for(int c=0;c<cases;c++)for(int a=0;a<5;a++)for(int g=0;g<5;g++)
            for(int d=0;d<5;d++)for(int m=0;m<5;m++)ids[k++]=job(c,a,g,d,m);
        return ids;
    }

    // Historical LayerFinder: six-connected erosion layers, starting at the
    // segmented tumor's outer boundary (layer 1). Layer 0 is not part of the profile.
    static double[] layers(SharedTumorModel model,int threshold) {
        int n=model.Length(), side=model.Xdim();
        int[] depth=new int[n];
        Arrays.fill(depth,-1);
        ArrayDeque<Integer> queue=new ArrayDeque<>();
        for(int z=0;z<side;z++)for(int y=0;y<side;y++)for(int x=0;x<side;x++) {
            int i=model.I(x,y,z);
            if(model.GetTumorAt(i)<=threshold)continue;
            boolean boundary=x==0||y==0||z==0||x==side-1||y==side-1||z==side-1;
            if(!boundary) {
                boundary=model.GetTumorAt(model.I(x-1,y,z))<=threshold||
                    model.GetTumorAt(model.I(x+1,y,z))<=threshold||
                    model.GetTumorAt(model.I(x,y-1,z))<=threshold||
                    model.GetTumorAt(model.I(x,y+1,z))<=threshold||
                    model.GetTumorAt(model.I(x,y,z-1))<=threshold||
                    model.GetTumorAt(model.I(x,y,z+1))<=threshold;
            }
            if(boundary){depth[i]=1;queue.add(i);}
        }
        double[] sum=new double[side*3+1];
        int[] count=new int[sum.length];
        while(!queue.isEmpty()) {
            int i=queue.removeFirst(), d=depth[i];
            sum[d]+=model.GetTotalDensityAt(i);
            count[d]++;
            int x=model.ItoX(i),y=model.ItoY(i),z=model.ItoZ(i);
            if(x>0)visit(model,depth,queue,model.I(x-1,y,z),d,threshold);
            if(x+1<side)visit(model,depth,queue,model.I(x+1,y,z),d,threshold);
            if(y>0)visit(model,depth,queue,model.I(x,y-1,z),d,threshold);
            if(y+1<side)visit(model,depth,queue,model.I(x,y+1,z),d,threshold);
            if(z>0)visit(model,depth,queue,model.I(x,y,z-1),d,threshold);
            if(z+1<side)visit(model,depth,queue,model.I(x,y,z+1),d,threshold);
        }
        int max=0;for(int i=1;i<count.length;i++)if(count[i]>0)max=i;
        double[] result=new double[max];
        for(int i=1;i<=max;i++)result[i-1]=sum[i]/count[i];
        return result;
    }

    static void visit(SharedTumorModel model,int[] depth,ArrayDeque<Integer> q,int i,int d,int threshold) {
        if(depth[i]<0 && model.GetTumorAt(i)>threshold){depth[i]=d+1;q.add(i);}
    }

    static long seed(int[] p) {
        long v=600000L+p[0];
        for(int i=1;i<5;i++)v=v*5+p[i];
        // Preserve historical seeds; the sixth division-rate index would
        // otherwise collide with a different base-5 parameter combination.
        return p[3]==5 ? v+1_000_000_000L : v;
    }

    static void run(Path input,Path output,List<Case> cases,String id) throws Exception {
        int[] p=parse(id,cases.size());
        Case c=cases.get(p[0]);
        Path file=output.resolve(id+".csv");
        if(!output.getFileName().toString().equals("figure6_growth_trajectories") && Files.isRegularFile(file)&&Files.size(file)>100)return;
        Path start=input.resolve(c.basename()+(c.year()==1?"_0.dat":"_365.dat"));
        Path end=input.resolve(c.basename()+(c.year()==1?"_365.dat":"_731.dat"));
        PatientCT initial=PatientCT.load(start), followup=PatientCT.load(end);
        if(initial.side!=followup.side)throw new IOException("Patient CT dimensions differ: "+id);
        int target=0;for(boolean b:followup.tumorMask)if(b)target++;
        long randomSeed=seed(p);
        // Output directory is an explicit experiment identity, never a shared destination.
        String experiment=output.getFileName().toString();
        boolean trajectory=experiment.equals("figure6_growth_trajectories");
        if(trajectory) experiment="figure6_old_endo_death";
        if (!Set.of("figure6_old_endo_death", "figure6", "figure6_0", "figure6_eq_100", "figure6_eq_0", "figure6_eq_0_baseline_endo", "figure6_baseline_endo_epi50").contains(experiment))
            throw new IllegalArgumentException("Unknown Figure 6 output directory: "+output);
        SharedTumorModel model;
        if(trajectory) {
            model=new SharedTumorModel(initial.side,false,false,0.0,randomSeed);
            model.GLUC_DIFF_STEP=300;
            model.SetupPatient(initial.hu,initial.tumorMask,p[1],p[2]);
        } else model=initial.initialize(p[1],p[2],randomSeed,
            experiment.equals("figure6_0") || experiment.equals("figure6_eq_0") || experiment.equals("figure6_eq_0_baseline_endo") || experiment.equals("figure6_baseline_endo_epi50"),
            experiment.equals("figure6_eq_0") || experiment.equals("figure6_eq_100"),
            experiment.equals("figure6_eq_0_baseline_endo"),
            experiment.equals("figure6_baseline_endo_epi50"));
        model.SetPatientRates(Math.pow(10,DIV[p[3]]),Math.pow(10,MOVE[p[4]]));
        int day=0;
        int volume=model.GetTumorVolume(TUMOR_THRESHOLD);
        boolean reached=volume>=target;
        StringBuilder history=new StringBuilder("day,volume_voxels\n");
        if(trajectory) history.append(day).append(',').append(volume).append('\n');
        while(!reached && day<MAX_DAYS) {
            model.Step();day++;
            volume=model.GetTumorVolume(TUMOR_THRESHOLD);
            reached=volume>=target;
            if(trajectory && (day%10==0 || reached || day==MAX_DAYS)) history.append(day).append(',').append(volume).append('\n');
        }
        if(trajectory) {
            Files.createDirectories(output);
            Path tmp=output.resolve(id+".csv.tmp");
            Files.writeString(tmp,history.toString());
            Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);
            return;
        }
        double[] layer=layers(model,TUMOR_THRESHOLD);
        StringBuilder header=new StringBuilder("patient_id,tumor_id,year_setting,angiogenesis,glycolysis,division_rate,movement_rate,seed,stopping_day,reached_target");
        StringBuilder row=new StringBuilder();
        row.append(c.patient()).append(',').append(c.tumor()).append(',').append(c.year())
           .append(',').append(p[1]).append(',').append(p[2])
           .append(',').append(DIV[p[3]]).append(',').append(MOVE[p[4]])
           .append(',').append(randomSeed).append(',').append(day).append(',').append(reached);
        for(int i=0;i<layer.length;i++) {
            header.append(",layer_").append(i);
            row.append(',').append(Double.toString(layer[i]));
        }
        Files.createDirectories(output);
        Path tmp=output.resolve(id+".csv.tmp");
        Files.writeString(tmp,header+"\n"+row+"\n");
        Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);
    }

    public static void main(String[] args) throws Exception {
        if(args.length<4)throw new IllegalArgumentException("Usage: patientRows.csv patientDataDir outputDir threads [jobIDs...]");
        Path csv=Path.of(args[0]), input=Path.of(args[1]), output=Path.of(args[2]);
        int threads=Integer.parseInt(args[3]);
        if(threads==0)threads=Runtime.getRuntime().availableProcessors();
        if(threads<1)throw new IllegalArgumentException("Invalid threads");
        List<Case> cases=cases(csv);
        ExecutorService pool=Executors.newFixedThreadPool(threads);
        CompletionService<String> done=new ExecutorCompletionService<>(pool);
        try {
            if(args.length>4) {
                for(int i=4;i<args.length;i++) {
                    String id=args[i];
                    done.submit(()->{run(input,output,cases,id);return id;});
                }
                for(int i=4;i<args.length;i++)System.out.println("DONE "+done.take().get());
            } else {
                BufferedReader stdin=new BufferedReader(new InputStreamReader(System.in));
                for(int i=0;i<threads;i++)System.out.println("READY");
                String line;
                while((line=stdin.readLine())!=null) {
                    if(line.equals("STOP"))break;
                    if(!line.startsWith("JOB "))continue;
                    String id=line.substring(4).trim();
                    done.submit(()->{
                        try {run(input,output,cases,id);synchronized(OUTPUT_LOCK){System.out.println("DONE "+id);}}
                        catch(Throwable e){synchronized(OUTPUT_LOCK){System.out.println("FAIL "+id+" "+e.toString().replace('\n',' '));}}
                        return id;
                    });
                }
                pool.shutdown();
                pool.awaitTermination(Long.MAX_VALUE,TimeUnit.DAYS);
            }
        } finally {pool.shutdownNow();}
    }
}
