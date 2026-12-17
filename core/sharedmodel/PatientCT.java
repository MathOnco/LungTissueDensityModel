package sharedmodel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Scanner;
import java.util.Locale;

/** Historical patient .dat: z,y,x dimensions, followed by HU and mask volumes. */
public final class PatientCT {
    public final int side;
    public final double[] hu;
    public final boolean[] tumorMask;

    private PatientCT(int side, double[] hu, boolean[] tumorMask) {
        this.side = side;
        this.hu = hu;
        this.tumorMask = tumorMask;
    }

    private static int dimension(Scanner scanner) throws IOException {
        double value = scanner.nextDouble();
        if (!Double.isFinite(value) || value < 1 || value != Math.rint(value) || value > Integer.MAX_VALUE)
            throw new IOException("Invalid patient CT dimension: " + value);
        return (int)value;
    }

    public static PatientCT load(Path path) throws IOException {
        // The legacy writer stores one comma-separated record. Scanner handles
        // line breaks too, so either layout can be read without changing order.
        try (Scanner scanner = new Scanner(Files.newBufferedReader(path))) {
            scanner.useLocale(Locale.ROOT);
            scanner.useDelimiter("[,\\s]+");
            int z = dimension(scanner), y = dimension(scanner), x = dimension(scanner);
            if (x < 1 || y < 1 || z < 1 || x != y || y != z)
                throw new IOException("SharedTumorModel requires cubic patient volumes");
            int n = Math.multiplyExact(Math.multiplyExact(x,y),z);
            double[] hu = new double[n];
            boolean[] mask = new boolean[n];
            for (int i=0; i<n; i++) hu[i] = scanner.nextDouble();
            for (int i=0; i<n; i++) mask[i] = scanner.nextDouble() > 0;
            if (scanner.hasNext()) throw new IOException("Unexpected trailing patient data");
            return new PatientCT(x,hu,mask);
        } catch (java.util.NoSuchElementException | IllegalStateException | ArithmeticException e) {
            throw new IOException("Malformed patient CT: " + path,e);
        }
    }

    public SharedTumorModel initialize(int angiogenesis, int glycolysis, long seed) {
        SharedTumorModel model = new SharedTumorModel(side,false,false,0.0,seed);
        model.SetupPatient(hu,tumorMask,angiogenesis,glycolysis);
        return model;
    }

    public SharedTumorModel initialize(int angiogenesis, int glycolysis, long seed, boolean caseZero) {
        return initialize(angiogenesis,glycolysis,seed,caseZero,false);
    }

    public SharedTumorModel initialize(int angiogenesis, int glycolysis, long seed,
                                       boolean caseZero, boolean equilibriumEndothelium) {
        return initialize(angiogenesis, glycolysis, seed, caseZero, equilibriumEndothelium, false);
    }

    public SharedTumorModel initialize(int angiogenesis, int glycolysis, long seed,
                                       boolean caseZero, boolean equilibriumEndothelium, boolean baselineEndothelium) {
        return initialize(angiogenesis, glycolysis, seed, caseZero, equilibriumEndothelium, baselineEndothelium, false);
    }

    public SharedTumorModel initialize(int angiogenesis, int glycolysis, long seed,
                                       boolean caseZero, boolean equilibriumEndothelium, boolean baselineEndothelium, boolean epi50) {
        return initialize(angiogenesis, glycolysis, seed, caseZero, equilibriumEndothelium, baselineEndothelium, epi50, false);
    }

    public SharedTumorModel initialize(int angiogenesis, int glycolysis, long seed,
                                       boolean caseZero, boolean equilibriumEndothelium, boolean baselineEndothelium, boolean epi50, boolean localCtEndothelium) {
        SharedTumorModel model = new SharedTumorModel(side,false,false,0.0,seed);
        model.SetupPatient(hu,tumorMask,angiogenesis,glycolysis,caseZero,equilibriumEndothelium,baselineEndothelium,epi50,localCtEndothelium);
        return model;
    }
}
