#!/usr/bin/env python3
"""Validate and merge 80 Figure 5A phenotype population matrices."""
import csv
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
FIELDS=["start","replicate","seed","stopping_day","occupied_voxels","reached_target","total_tumor_population"]+[f"a{a}_g{g}" for a in range(5) for g in range(5)]

def validate(path,job,required=True):
    if not path.is_file():
        if required:raise FileNotFoundError(path)
        return False
    with path.open(newline="") as f:
        reader=csv.DictReader(f)
        if reader.fieldnames!=FIELDS:raise ValueError(f"Invalid columns: {path}")
        rows=list(reader)
    if len(rows)!=1:raise ValueError(f"Expected one row: {path}")
    row=rows[0]
    start,rep=map(int,job.split("_"))
    if row["start"]!=("high" if start==0 else "low") or int(row["replicate"])!=rep or int(row["seed"])!=5500000+start*100+rep:
        raise ValueError(f"Wrong job metadata: {path}")
    day=int(row["stopping_day"]);occupied=int(row["occupied_voxels"])
    if day<0 or day>1000000 or occupied<0 or occupied>27000:
        raise ValueError(f"Invalid stop metrics: {path}")
    if row["reached_target"] not in ("true","false") or (occupied>13500)!=(row["reached_target"]=="true"):
        raise ValueError(f"Invalid reached flag: {path}")
    values=[int(row[k]) for k in FIELDS[7:]]
    if min(values)<0 or sum(values)!=int(row["total_tumor_population"]):
        raise ValueError(f"Invalid phenotype population matrix: {path}")
    return row

def main():
    folder=ROOT/"resultsData/figure5A_dt200/jobs"
    rows=[validate(folder/f"{s}_{r}.csv",f"{s}_{r}") for s in range(2) for r in range(1,41)]
    out=ROOT/"resultsData/figure5A_dt200/merged.csv"
    out.parent.mkdir(parents=True,exist_ok=True)
    temp=out.with_suffix(".csv.tmp")
    with temp.open("w",newline="") as f:
        writer=csv.DictWriter(f,fieldnames=FIELDS)
        writer.writeheader();writer.writerows(rows)
    temp.replace(out)
    print(f"Merged {len(rows)} Figure 5A jobs into {out}")

if __name__=="__main__":
    main()
