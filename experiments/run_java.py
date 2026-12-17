"""Shared Java experiment launcher used by editor scripts and GitHub Actions."""
from pathlib import Path
import os
import shutil
import subprocess

ROOT = Path(__file__).resolve().parents[1]

def java_command(task: str, *arguments: object) -> list[str]:
    wrapper = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
    wrapper_jar = ROOT / "gradle" / "wrapper" / "gradle-wrapper.jar"
    # This repository currently has wrapper scripts but no wrapper JAR.
    # Prefer the wrapper when complete; otherwise use installed Gradle.
    if wrapper.is_file() and wrapper_jar.is_file():
        launcher = [str(wrapper)] if os.name == "nt" else ["bash", str(wrapper)]
    elif (conda_gradle := next((p for prefix in [ROOT / ".venv", Path(os.environ["CONDA_PREFIX"]) if os.environ.get("CONDA_PREFIX") else None]
                                if prefix is not None
                                for p in sorted((prefix / "share").glob("gradle-*/bin/gradle.bat" if os.name == "nt" else "gradle-*/bin/gradle"), reverse=True)
                                if p.is_file()), None)):
        launcher = [str(conda_gradle)]
    elif shutil.which("gradle.bat" if os.name == "nt" else "gradle"):
        launcher = [shutil.which("gradle.bat" if os.name == "nt" else "gradle")]
    else:
        raise RuntimeError(
            "Gradle is not installed and gradle/wrapper/gradle-wrapper.jar is missing. "
            "Install Gradle 9.3+ and JDK 25, then retry."
        )
    if any("@@" in str(value) for value in arguments):
        raise ValueError("Experiment arguments cannot contain '@@'.")
    command = launcher + ["--no-daemon", task,
                          "-PexperimentArgs=" + "@@".join(map(str, arguments))]
    return command


def run_java(task: str, *arguments: object) -> None:
    command = java_command(task, *arguments)
    print("Running:", " ".join(command), flush=True)
    subprocess.run(command, cwd=ROOT, check=True)
