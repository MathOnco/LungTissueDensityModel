package sharedmodel;

/** Interactive synthetic-tissue example using the original scientific model. */
public final class WatchTumor {
    public static void main(String[] args) {
        double mutation = args.length > 0 ? Double.parseDouble(args[0]) : 0.0;
        double density = args.length > 1 ? Double.parseDouble(args[1]) : 0.5;
        if (!Double.isFinite(density) || density < 0.1 || density > 1.0)
            throw new IllegalArgumentException("Density must be between 0.1 and 1.0");
        int side = 30;
        SharedTumorModel model = new SharedTumorModel(side, false, true, mutation, 12345L);
        model.Setup(density, 0, 0);
        int phenotype = mutation == 0.0 ? 1 : 0;
        model.SeedTumor(side / 2, side / 2, side / 2, phenotype, phenotype, 1000);
        int day = 0;
        while (day < 50000 && model.GetTumorOccupiedVoxels() < 13500) {
            model.Step();
            day++;
        }
        System.out.println("Finished at day " + day);
    }
}
