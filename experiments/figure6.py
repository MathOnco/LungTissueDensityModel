"""Figure 6: 45 patient intervals x 625 combinations, with raw simulation outputs.

Use --job repeatedly for selected runs, or --worker for persistent cluster mode.
The published dataset uses the original endothelial death rate (0.000435).
The historical output name is figure6_old_endo_death.
The 3 largest tumors (modelRad >= 29) are excluded as in the manuscript.
"""
import argparse
import csv
from pathlib import Path
from run_java import ROOT, run_java

DIVISION_LOG10 = (-2.0, -1.75, -1.5, -1.25, -1.0)
MOVEMENT_LOG10 = (-5.0, -4.5, -4.0, -3.5, -3.0)

def cases():
    with (ROOT / "patientData" / "patientRows.csv").open(newline="") as file:
        return [row for row in csv.DictReader(file) if int(row["modelRad"]) < 29]

def jobs():
    # Request jobs in increasing proliferation + migration index. Within each
    # tier, preserve deterministic order across rates, cases, and phenotypes.
    return [f"{c}_{a}_{g}_{d}_{m}"
            for total in range(9)
            for d in range(5) for m in range(5) if d + m == total
            for c in range(len(cases()))
            for a in range(5) for g in range(5)]

def output_folder(case="100", endothelial_equilibrium=False, baseline_endothelium=False, epi50=False):
    if epi50:
        return "figure6_baseline_endo_epi50"
    if baseline_endothelium:
        return "figure6_eq_0_baseline_endo"
    return ("figure6_eq_" + case) if endothelial_equilibrium else ("figure6_old_endo_death" if case == "100" else "figure6_0")

def pending_jobs(case="100", endothelial_equilibrium=False, baseline_endothelium=False, epi50=False):
    output = ROOT / "resultsData" / output_folder(case, endothelial_equilibrium, baseline_endothelium, epi50)
    return [job for job in jobs() if not (output / (job + ".csv")).is_file()]

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--case", choices=("100", "0"), default="100", help="100: original initialization; 0: CT-density malignant epithelium inside mask")
    p.add_argument("--equilibrated-endothelium", action="store_true", help="Initialize endothelium at angiogenesis- and occupancy-dependent equilibrium inside the segmentation")
    p.add_argument("--baseline-endothelium", action="store_true", help="Partition CT cellularity into baseline endothelium and tumor; requires --case 0")
    p.add_argument("--epi50", action="store_true", help="CT-local normal endothelium and half shell epithelial retention; requires --case 0")
    p.add_argument("--worker", action="store_true", help="Read JOB <id>/STOP from stdin; emit READY/DONE/FAIL")
    p.add_argument("--threads", type=int, default=0, help="0 uses all logical CPUs")
    p.add_argument("--job", action="append", help="Run selected job ID; repeatable")
    p.add_argument("--list-jobs", action="store_true", help="Print all deterministic job IDs")
    p.add_argument("--list-pending-jobs", action="store_true", help="Print jobs without existing CSV results")
    args = p.parse_args()
    if args.baseline_endothelium and (args.case != "0" or args.equilibrated_endothelium):
        p.error("--baseline-endothelium requires --case 0 without --equilibrated-endothelium")
    if args.epi50 and (args.case != "0" or args.equilibrated_endothelium or args.baseline_endothelium):
        p.error("--epi50 requires --case 0 and no other initialization flags")
    ids = jobs()
    if args.list_pending_jobs:
        print("\n".join(pending_jobs(args.case, args.equilibrated_endothelium, args.baseline_endothelium, args.epi50)))
        return
    if args.list_jobs:
        print("\n".join(ids))
        return
    if args.job:
        unknown = set(args.job) - set(ids)
        if unknown:
            p.error("Unknown job IDs: " + ", ".join(sorted(unknown)))
    if args.worker and args.job:
        p.error("--worker and --job are mutually exclusive")
    if not args.worker and not args.job:
        p.error("Specify --worker or one or more --job IDs (use --list-jobs for the full grid)")
    selected = [] if args.worker else args.job
    run_java("figure6", "patientData/patientRows.csv", "patientData/HalTumors",
             "resultsData/" + output_folder(args.case, args.equilibrated_endothelium, args.baseline_endothelium, args.epi50), args.threads, *selected)

if __name__ == "__main__":
    main()
