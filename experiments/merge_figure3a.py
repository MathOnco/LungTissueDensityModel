"""Merge fixed-phenotype distributed replicate files after final cluster sync."""
import csv
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / "resultsData/figure3A_dt200"
FIELDS = ["normal_density","angiogenesis_pheno","consumption_pheno","replicate",
          "seed","days","occupied_voxels","reached_target"]
DENSITIES = (0.1,0.2,0.3,0.5,0.7,0.9)

def main():
    expected={(di,a,g) for di in range(6) for a in range(5) for g in range(5)}
    rows=[]
    for di,a,g in sorted(expected):
        for rep in range(1,11):
            file=BASE/"jobs"/f"{di}_{a}_{g}_{rep}.csv"
            with file.open(newline="") as f:
                records=list(csv.DictReader(f))
            if len(records)!=1: raise ValueError(f"Invalid {file}")
            row=records[0]
            seed=3300000+di*250+a*50+g*10+rep
            if (abs(float(row["normal_density"])-DENSITIES[di])>1e-9 or
                int(row["angiogenesis_pheno"])!=a or int(row["consumption_pheno"])!=g or
                int(row["replicate"])!=rep or int(row["seed"])!=seed):
                raise ValueError(f"Wrong job parameters: {file}")
            rows.append(row)
    if len(rows)!=1500: raise ValueError("Expected 1500 rows")
    dest=BASE/"heatmap_replicates.csv"
    with dest.open("w",newline="") as f:
        writer=csv.DictWriter(f,fieldnames=FIELDS)
        writer.writeheader()
        writer.writerows(rows)
    print(f"Merged {len(rows)} Figure 3A replicates into {dest}")

if __name__=="__main__":
    main()
