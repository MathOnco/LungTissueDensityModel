package sharedmodel;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

/** Fixed-thread-pool Figure 4 replicates; one JVM per machine. */
public final class Figure4Batch {
    static void npy(ZipOutputStream zip, String name, int side, String dtype, byte[] data) throws IOException {
        zip.putNextEntry(new ZipEntry(name + ".npy"));
        String shape = "(" + side + ", " + side + ", " + side + ")";
        String dict = "{'descr': '" + dtype + "', 'fortran_order': False, 'shape': " + shape + ", }";
        int padding = (16 - ((10 + dict.length() + 1) % 16)) % 16;
        String header = dict + " ".repeat(padding) + "\n";
        zip.write(new byte[]{(byte)0x93,'N','U','M','P','Y',1,0,(byte)(header.length()&255),(byte)(header.length()>>8)});
        zip.write(header.getBytes(StandardCharsets.US_ASCII));
        zip.write(data);
        zip.closeEntry();
    }
    static byte[] floats(float[] a) {
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(a.length*4).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        for (float v : a) b.putFloat(v);
        return b.array();
    }
    static byte[] ints(int[] a) {
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(a.length*4).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        for (int v : a) b.putInt(v);
        return b.array();
    }
    static void run(Path root, String panel, int rep, int side, int maxDays, int target,
                    double mutation, int a0, int g0, int initialCells, long seedBase) throws Exception {
        Path dir = root.resolve(String.format(Locale.ROOT,"rep%02d",rep));
        Path output = dir.resolve("spatial.npz");
        Path summary = dir.resolve("summary.csv");
        if (Files.isRegularFile(output) && Files.size(output)>0 && Files.isRegularFile(summary)) {
            System.err.println(panel+" rep "+rep+" already complete");
            return;
        }
        Files.createDirectories(dir);
        double density = panel.equals("A") ? 0.1 : 0.9;
        long seed = seedBase + rep;
        SharedTumorModel model = new SharedTumorModel(side,false,false,mutation,seed);
        model.Setup(density,0,0);
        model.SeedTumor(side/2,side/2,side/2,a0,g0,initialCells);
        int day=0;
        while (day<maxDays && model.GetTumorOccupiedVoxels()<target) {model.Step();day++;}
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
            npy(zip,"total_population",side,"<i4",ints(total));
            npy(zip,"mean_angiogenesis",side,"<f4",floats(angio));
            npy(zip,"mean_glycolysis",side,"<f4",floats(glyco));
        }
        Files.move(tmp,output,StandardCopyOption.REPLACE_EXISTING);
        String header="panel,replicate,density,mutation_probability,seed,days,occupied_voxels,reached_target,tumor_population,side,initial_angiogenesis,initial_glycolysis,initial_cells\n";
        String row=String.format(Locale.ROOT,"%s,%d,%.1f,%.8g,%d,%d,%d,%s,%d,%d,%d,%d,%d%n",
            panel,rep,density,mutation,seed,day,model.GetTumorOccupiedVoxels(),
            model.GetTumorOccupiedVoxels()>=target,model.GetTumorPop(),side,a0,g0,initialCells);
        Files.writeString(summary,header+row);
        System.err.println(panel+" rep "+rep+" finished day "+day);
    }

    /** Sample the running simulation JVM (not the Gradle launcher). */
    static final class MemoryMonitor implements AutoCloseable {
        final Thread thread;
        volatile boolean running=true;
        MemoryMonitor(Path root) throws IOException {
            Files.createDirectories(root);
            Path csv=root.resolve("memory.csv");
            Files.writeString(csv,"elapsed_seconds,rss_mb,heap_used_mb,heap_committed_mb,heap_max_mb,process_cpu_seconds\\n");
            long start=System.nanoTime();
            thread=new Thread(()->{
                com.sun.management.OperatingSystemMXBean os =
                    java.lang.management.ManagementFactory.getPlatformMXBean(com.sun.management.OperatingSystemMXBean.class);
                while(running){
                    Runtime rt=Runtime.getRuntime();
                    double elapsed=(System.nanoTime()-start)/1e9;
                    double rss=rssMb();
                    double cpu=os==null?Double.NaN:os.getProcessCpuTime()/1e9;
                    String row=String.format(Locale.ROOT,"%.3f,%.3f,%.3f,%.3f,%.3f,%.3f%n",
                        elapsed,rss,(rt.totalMemory()-rt.freeMemory())/1048576.0,
                        rt.totalMemory()/1048576.0,rt.maxMemory()/1048576.0,cpu);
                    try {Files.writeString(csv,row,StandardOpenOption.APPEND);}
                    catch(IOException e){System.err.println("Memory monitor write failed: "+e);break;}
                    try {Thread.sleep(2000);}catch(InterruptedException e){break;}
                }
            },"figure4-memory-monitor");
            thread.setDaemon(true);
            thread.start();
            System.err.println("Monitoring JVM memory: "+csv.toAbsolutePath());
        }
        static double rssMb(){
            long pid=ProcessHandle.current().pid();
            boolean windows=System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win");
            String[] cmd=windows
                ?new String[]{"powershell.exe","-NoProfile","-NonInteractive","-Command",
                    "(Get-Process -Id "+pid+").WorkingSet64"}
                :new String[]{"ps","-o","rss=","-p",Long.toString(pid)};
            try {
                Process p=new ProcessBuilder(cmd).redirectErrorStream(true).start();
                String output;
                try(InputStream in=p.getInputStream()){output=new String(in.readAllBytes(),StandardCharsets.UTF_8).trim();}
                if(p.waitFor(3,TimeUnit.SECONDS)&&p.exitValue()==0){
                    long value=Long.parseLong(output);
                    return windows?value/1048576.0:value/1024.0;
                }
                p.destroyForcibly();
            }catch(Exception ignored){}
            return Double.NaN;
        }
        public void close(){
            running=false;
            thread.interrupt();
            try{thread.join(4000);}catch(InterruptedException e){Thread.currentThread().interrupt();}
        }
    }
    public static void main(String[] args) throws Exception {
        if(args.length<2)throw new IllegalArgumentException("Usage: panel(A|B) outputRoot [reps=10] [threads=available] [side=30] [maxDays=10000] [target=13500] [mutation=.01] [a0=0] [g0=0] [initialCells=1000] [seedBase=400000]");
        String panel=args[0].toUpperCase(Locale.ROOT);
        if(!panel.equals("A")&&!panel.equals("B"))throw new IllegalArgumentException("Panel must be A or B");
        Path root=Path.of(args[1]);
        int reps=args.length>2?Integer.parseInt(args[2]):10;
        int threads=args.length>3?Integer.parseInt(args[3]):0;
        if (threads == 0) threads = Runtime.getRuntime().availableProcessors();
        int side=args.length>4?Integer.parseInt(args[4]):30;
        int days=args.length>5?Integer.parseInt(args[5]):10000;
        int target=args.length>6?Integer.parseInt(args[6]):13500;
        double mutation=args.length>7?Double.parseDouble(args[7]):0.01;
        int a0=args.length>8?Integer.parseInt(args[8]):0;
        int g0=args.length>9?Integer.parseInt(args[9]):0;
        int initial=args.length>10?Integer.parseInt(args[10]):1000;
        long seed=args.length>11?Long.parseLong(args[11]):400000L;
        if(reps<1||threads<1||side<2||target<1||target>side*side*side||days<1||initial<1||a0<0||a0>4||g0<0||g0>4)throw new IllegalArgumentException("Invalid arguments");
        ExecutorService pool=Executors.newFixedThreadPool(Math.min(threads,reps));
        CompletionService<Void> done=new ExecutorCompletionService<>(pool);
        try (MemoryMonitor monitor=new MemoryMonitor(root)) {
            for(int i=1;i<=reps;i++){final int rep=i;done.submit(()->{run(root,panel,rep,side,days,target,mutation,a0,g0,initial,seed);return null;});}
            for(int i=0;i<reps;i++)done.take().get();
        } finally {pool.shutdownNow();}
    }
}
