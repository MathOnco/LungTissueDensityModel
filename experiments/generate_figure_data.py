"""Local adapters for original Java tasks; never overwrite saved paper results."""
import argparse
import os
from pathlib import Path
from run_java import run_java


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('panel', choices=['3a','3bc','4','5a','5b'])
    p.add_argument('--output', type=Path, required=True)
    p.add_argument('--threads', type=int, default=os.cpu_count() or 1)
    p.add_argument('--ct', type=Path, help='Authorized original ScaledLung.csv (5a/5b only)')
    p.add_argument('--run', action='store_true', help='Explicitly start simulations')
    a = p.parse_args()
    out = a.output.resolve()
    if out.exists():
        p.error('Output must be a new directory')
    if a.threads < 1:
        p.error('Threads must be positive')
    if a.panel == '3a':
        task, args = 'figure3a', [out/'heatmap_replicates.csv',30,13500,50000,a.threads]
    elif a.panel == '3bc':
        task, args = 'figure3bc', [out,30,4200,10000]
    elif a.panel == '4':
        task, args = 'figure4bc', [out,a.threads,30,10000,13500,20,1000,*[f'{d}_{m}_{r:02d}' for d in range(5) for m in range(3) for r in range(1,11)]]
    else:
        if not a.ct or not a.ct.is_file():
            p.error('An authorized original CT input is required')
        n = 40 if a.panel == '5a' else 10
        task, args = f'figure{a.panel}Jobs', [a.ct.resolve(),out,a.threads,1000000,*[f'{s}_{r}' for s in range(2) for r in range(1,n+1)]]
    print(task, *args)
    if a.run:
        out.mkdir(parents=True, exist_ok=False)
        run_java(task,*args)
    else:
        print('Dry run only; add --run to start simulations.')

if __name__ == '__main__':
    main()
