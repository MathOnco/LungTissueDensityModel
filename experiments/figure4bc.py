"""Run Figure 4BC locally, or as a persistent cluster worker.

The paper dataset records every 20 days; plotting selects every 100 days.
All 150 job IDs are deterministic: density-index_mutation-index_replicate.
"""
import argparse
from run_java import ROOT, run_java

DENSITIES = (0.1, 0.3, 0.5, 0.7, 0.9)
MUTATIONS = (0.001, 0.01, 0.1)

def jobs():
    return [f"{d}_{m}_{r:02d}" for d in range(5) for m in range(3) for r in range(1, 11)]

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--smoke-test", action="store_true", help="Exercise Java worker without simulation or output files")
    p.add_argument("--worker", action="store_true", help="Read JOB <id> and STOP from stdin; emit READY/DONE/FAIL")
    p.add_argument("--threads", type=int, default=0, help="0 uses all logical CPUs")
    p.add_argument("--side", type=int, default=30)
    p.add_argument("--days", type=int, default=10000)
    p.add_argument("--target", type=int, default=13500)
    p.add_argument("--interval", type=int, default=20, help="Simulation days between phenotype samples")
    p.add_argument("--initial-cells", type=int, default=1000)
    p.add_argument("--job", action="append", choices=jobs(), help="Run specific job IDs (repeatable)")
    args = p.parse_args()
    selected = [] if args.worker else (args.job or jobs())
    output = ROOT / "resultsData" / "figure4BC_seed1000"
    if not args.smoke_test:
        output.mkdir(parents=True, exist_ok=True)
    run_java("figure4bc", "--smoke" if args.smoke_test else output.relative_to(ROOT), args.threads, args.side,
             args.days, args.target, args.interval, args.initial_cells, *selected)

if __name__ == "__main__":
    main()
