"""Derive CT layer profiles and score completed Figure 6 simulations.

Run from repository root: python experiments/figure6_analysis.py
No simulations are executed. Requires numpy.
"""
import csv
import math
import argparse
from collections import deque
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[1]
PATIENT = ROOT / "patientData"
RESULTS = ROOT / "resultsData" / "figure6"
OUTPUT = ROOT / "resultsData" / "figure6_analysis"


def load_ct(path):
    # Historical .dat format: z,y,x dimensions, followed by HU and binary mask.
    values = np.fromstring(path.read_text(), sep=",")
    if values.size < 3:
        raise ValueError(f"Empty CT file: {path}")
    dims = tuple(int(x) for x in values[:3])
    if any(x <= 0 for x in dims) or any(float(a) != b for a, b in zip(values[:3], dims)):
        raise ValueError(f"Invalid CT dimensions: {path}")
    n = math.prod(dims)
    if values.size != 3 + 2 * n:
        raise ValueError(f"Unexpected CT length in {path}: {values.size}, expected {3+2*n}")
    hu = values[3:3+n].reshape(dims)
    mask = values[3+n:].reshape(dims) > 0
    density = np.clip((hu + 1000.0) / 1100.0, 0.0, 1.0)
    if not np.isfinite(density).all():
        raise ValueError(f"Nonfinite CT density: {path}")
    return density, mask


def layer_means(density, mask):
    """Six-connected inward erosion; first boundary layer is index 0 in output."""
    if not mask.any():
        raise ValueError("Empty segmented tumor")
    shape = mask.shape
    depth = np.full(shape, -1, dtype=np.int32)
    q = deque()
    for z, y, x in np.argwhere(mask):
        if (z == 0 or y == 0 or x == 0 or z == shape[0]-1 or
            y == shape[1]-1 or x == shape[2]-1 or
            not (mask[z-1,y,x] and mask[z+1,y,x] and
                 mask[z,y-1,x] and mask[z,y+1,x] and
                 mask[z,y,x-1] and mask[z,y,x+1])):
            depth[z,y,x] = 0
            q.append((int(z), int(y), int(x)))
    while q:
        z, y, x = q.popleft()
        for dz, dy, dx in ((1,0,0),(-1,0,0),(0,1,0),(0,-1,0),(0,0,1),(0,0,-1)):
            zz, yy, xx = z+dz, y+dy, x+dx
            if (0 <= zz < shape[0] and 0 <= yy < shape[1] and 0 <= xx < shape[2]
                and mask[zz,yy,xx] and depth[zz,yy,xx] < 0):
                depth[zz,yy,xx] = depth[z,y,x] + 1
                q.append((zz,yy,xx))
    if (depth[mask] < 0).any():
        raise ValueError("Unassigned tumor voxels")
    return [float(density[depth == k].mean()) for k in range(int(depth.max())+1)]


def layer_score(model, ct):
    # Runner.kt ScoreModel: missing layers contribute an absolute difference of 1.
    n = max(len(model), len(ct))
    if n == 0:
        raise ValueError("No model or CT layers")
    return 1.0 - sum(abs(model[i]-ct[i]) if i < min(len(model),len(ct)) else 1.0
                     for i in range(n)) / n


def write_csv(path, rows, fields):
    with path.open("w", newline="") as file:
        writer = csv.DictWriter(file, fieldnames=fields)
        writer.writeheader()
        writer.writerows(rows)


def main():
    global RESULTS
    parser = argparse.ArgumentParser()
    parser.add_argument("--extended", action="store_true", help="Include new division-rate slice without overwriting baseline")
    parser.add_argument("--exclude-slowest", action="store_true", help="Use division indices 1..5, excluding log10=-2.0")
    parser.add_argument("--eq-0", action="store_true")
    parser.add_argument("--epi50", action="store_true")
    parser.add_argument("--old-endo-death", action="store_true")
    args = parser.parse_args()
    if args.old_endo_death and (args.epi50 or args.eq_0 or args.extended or args.exclude_slowest):
        parser.error("--old-endo-death cannot be combined with other variants")
    if args.epi50 and (args.eq_0 or args.extended or args.exclude_slowest):
        parser.error("--epi50 cannot be combined with other variants")
    if args.eq_0 and (args.extended or args.exclude_slowest):
        parser.error("--eq-0 cannot be combined with other variants")
    if args.extended and args.exclude_slowest:
        parser.error("Choose one of --extended or --exclude-slowest")
    with (PATIENT / "patientRows.csv").open(newline="") as file:
        cases = [r for r in csv.DictReader(file) if int(r["modelRad"]) < 29]
    if len(cases) != 45:
        raise ValueError(f"Expected 45 cases, got {len(cases)}")
    output = ROOT / "resultsData" / ("figure6_analysis_no_slowest" if args.exclude_slowest else "figure6_analysis_extended" if args.extended else "figure6_analysis")
    if args.old_endo_death:
        RESULTS = ROOT / "resultsData" / "figure6_old_endo_death"
        output = ROOT / "resultsData" / "figure6_analysis_old_endo_death"
    if args.epi50:
        RESULTS = ROOT / "resultsData" / "figure6_baseline_endo_epi50"
        output = ROOT / "resultsData" / "figure6_analysis_epi50"
    if args.eq_0:
        RESULTS = ROOT / "resultsData" / "figure6_eq_0"
        output = ROOT / "resultsData" / "figure6_analysis_eq_0"
    output.mkdir(parents=True, exist_ok=True)
    profiles = {}
    profile_rows = []
    for index, case in enumerate(cases):
        patient, tumor, year = case["patient"], case["tumorID"], int(case["yearSetting"])
        suffix = 365 if year == 1 else 731
        path = PATIENT / "HalTumors" / f"{patient}_{tumor}_{suffix}.dat"
        density, mask = load_ct(path)
        layers = layer_means(density, mask)
        profiles[index] = layers
        profile_rows.append(dict(case_index=index, patient_id=patient, tumor_id=tumor,
                                 year_setting=year, ct_file=path.name,
                                 segmented_voxels=int(mask.sum()), layer_count=len(layers),
                                 **{f"layer_{i}": x for i,x in enumerate(layers)}))
    max_ct = max(map(len, profiles.values()))
    write_csv(output / "ct_layer_profiles.csv", profile_rows,
              ["case_index","patient_id","tumor_id","year_setting","ct_file",
               "segmented_voxels","layer_count"]+[f"layer_{i}" for i in range(max_ct)])

    scored = []
    seen = set()
    for path in sorted(list(RESULTS.glob("*.csv")) + (list((ROOT / "resultsData" / "figure6_extension").glob("*.csv")) if (args.extended or args.exclude_slowest) else [])):
        parts = path.stem.split("_")
        if len(parts) != 5 or not all(p.isdigit() for p in parts):
            continue
        key = tuple(map(int,parts))
        if args.exclude_slowest and key[3] == 0:
            continue
        if key in seen:
            raise ValueError(f"Duplicate job: {key}")
        seen.add(key)
        case_index, a, g, d, m = key
        if not (0 <= case_index < len(cases) and (0 <= a < 5 and 0 <= g < 5 and (1 <= d <= 5 if args.exclude_slowest else 0 <= d < (6 if args.extended else 5)) and 0 <= m < 5)):
            raise ValueError(f"Invalid job ID: {path.name}")
        with path.open(newline="") as file:
            records = list(csv.DictReader(file))
        if len(records) != 1:
            raise ValueError(f"Expected one row: {path}")
        row = records[0]
        case = cases[case_index]
        if (row["patient_id"], row["tumor_id"], int(row["year_setting"])) != (
            case["patient"], case["tumorID"], int(case["yearSetting"])):
            raise ValueError(f"Case identity mismatch: {path}")
        cols = sorted((c for c in row if c.startswith("layer_")), key=lambda c:int(c.split("_")[1]))
        if cols != [f"layer_{i}" for i in range(len(cols))]:
            raise ValueError(f"Noncontiguous layer columns: {path}")
        model = [float(row[c]) for c in cols]
        if not model or not np.isfinite(model).all():
            raise ValueError(f"Invalid model layers: {path}")
        day = int(row["stopping_day"])
        if not 0 <= day <= 730:
            raise ValueError(f"Invalid stopping day: {path}")
        scored.append(dict(case_index=case_index, patient_id=row["patient_id"],
                           tumor_id=row["tumor_id"], year_setting=row["year_setting"],
                           angiogenesis=row["angiogenesis"], glycolysis=row["glycolysis"],
                           division_rate=row["division_rate"], movement_rate=row["movement_rate"],
                           stopping_day=day, reached_target=row["reached_target"],
                           layer_score=layer_score(model,profiles[case_index]),
                           day_score=1.0-abs(day-365)/365.0,
                           overall_score=(layer_score(model,profiles[case_index])+
                                          (1.0-abs(day-365)/365.0))/2))
    expected = 45 * 5 * 5 * (6 if args.extended else 5) * 5
    if len(seen) != expected:
        raise ValueError(f"Incomplete sweep: {len(seen)} / {expected} jobs")
    fields = list(scored[0])
    write_csv(output / "scored_sweep.csv", scored, fields)

    # Reproduce PatientGA.py VCvsDMplots: independent maxima for each score
    # within each case and displayed parameter pair, then mean across cases.
    for panel, x, y, score in (
        ("B","angiogenesis","glycolysis","layer_score"),
        ("C","division_rate","movement_rate","layer_score"),
        ("D","angiogenesis","glycolysis","day_score"),
        ("E","division_rate","movement_rate","day_score")):
        maxima = {}
        for r in scored:
            key = (r["case_index"],r[x],r[y])
            maxima[key] = max(maxima.get(key,-float("inf")),r[score])
        groups = {}
        for (_,vx,vy),value in maxima.items():
            groups.setdefault((vx,vy),[]).append(value)
        rows = [{x:vx,y:vy,"mean_score":sum(values)/len(values),"n_cases":len(values)}
                for (vx,vy),values in sorted(groups.items())]
        if len(rows) != (30 if args.extended and panel in ("C","E") else 25) or any(r["n_cases"] != 45 for r in rows):
            raise ValueError(f"Unexpected panel {panel} dimensions")
        write_csv(output / f"panel_{panel}.csv", rows, [x,y,"mean_score","n_cases"])
    print(f"Saved 45 CT profiles, {len(scored)} scored simulations, and panels B-E to {output}")


if __name__ == "__main__":
    main()
