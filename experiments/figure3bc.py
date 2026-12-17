"""Generate the Figure 3B/C boundary-depth profiles."""
from run_java import ROOT, run_java

if __name__ == "__main__":
    folder = ROOT / "resultsData/figure3BC_fixed"
    folder.mkdir(parents=True, exist_ok=True)
    run_java("figure3bc", folder.relative_to(ROOT), 30, 4200, 10000)
