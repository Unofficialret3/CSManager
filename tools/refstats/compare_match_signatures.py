"""Fail CI unless all three OS artifacts contain identical full-series signatures."""
import argparse
import json
from pathlib import Path

OS_NAMES = ("ubuntu-latest", "windows-latest", "macos-latest")


def compare_artifacts(root):
    """Require each same-workflow matrix artifact; missing OS evidence is a failure."""
    reports = []
    for name in OS_NAMES:
        directory = Path(root) / ("j-series-" + name)
        report = json.loads((directory / "signatures.json").read_text(encoding="utf-8"))
        verification = json.loads((directory / "verification.json").read_text(encoding="utf-8"))
        if (len(report) != 3 or verification != dict(aborts=0, oneTickReplayIdentical=True,
                                                    serialParallelIdentical=True, series=3)):
            raise AssertionError("Incomplete acceptance artifact: " + name)
        if [r["seed"] for r in report] != list(range(1101101000, 1101101003)):
            raise AssertionError("Unexpected determinism seed cohort: " + name)
        reports.append(report)
    if not reports[0] == reports[1] == reports[2]:
        raise AssertionError("Linux/Windows/macOS full-series signatures differ")
    return reports[0]


def main():
    """Compare only artifacts downloaded from this workflow execution."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("artifacts", type=Path)
    args = parser.parse_args()
    report = compare_artifacts(args.artifacts)
    print(f"Linux/Windows/macOS agree on all {len(report)} series event/statistics hashes and outcomes.")


if __name__ == "__main__":
    main()
