"""Verify a standalone style observer against all excluded canonical pilot contexts."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import gzip
import json
from pathlib import Path
import subprocess
from style_capture import STYLES, ROOT, sha
from trace_validation import validate_rows


def observer_identity(classes):
    """Pin the exact observer and frozen simulator executable independently of display code."""
    return dict(javaSha256=sha(Path(__file__).with_name("Gate4StyleTrace.java")),
                classes={str(p.resolve()):sha(p) for p in sorted(classes.rglob("*.class"))},
                runtimeManifestSha256=sha(ROOT / "generated/gate4-style-pilot/runtime-manifest.json"))


def main():
    """Run complete one-tick observer series; compare full identities, not display pairs."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('output', type=Path)
    parser.add_argument('--classes', type=Path, default=Path('generated/gate4-style-traces/classes'))
    parser.add_argument('--only', default='')
    args = parser.parse_args()
    observer = observer_identity(args.classes)
    if not observer["classes"]: raise ValueError("Missing observer classes")
    args.output.mkdir(parents=True, exist_ok=True)
    jobs = [(style, best) for style in STYLES for best in (1, 3)
            if not args.only or style == args.only]

    def run(job):
        style, best = job
        name = style + ('-Map1' if best == 1 else '-BO3')
        output = args.output / (name + '.jsonl.gz')
        command = ['java', '-Xmx512m', '-cp', str(args.classes) +
            ':generated/gate4-style-pilot/classes:generated/gate4-style-pilot/lib/*',
            'io.github.unofficialret3.cssim.batch.Gate4StyleTrace', str(output),
            str(4204100000 if best == 1 else 4204200000), 'data/match-pools/active-v1.json',
            str(best), 'Map1' if best == 1 else '-', style]
        subprocess.run(command, check=True, capture_output=True, text=True)
        with gzip.open(output, 'rt') as stream:
            rows = [json.loads(line) for line in stream]
        signatures = [r['signature'] for r in rows if r['kind'] == 'signature']
        original = json.loads((Path('generated/gate4-style-pilot/serial') /
            name / 'series-0001/signature.json').read_text())
        if signatures != [original]:
            raise ValueError('Observer changes full-series canonical identity: ' + name)
        original_dir = ROOT / 'generated/gate4-style-pilot/serial' / name / 'series-0001'
        with gzip.open(original_dir / 'events.jsonl.gz', 'rt') as stream:
            next(stream)
            events = [json.loads(line) for line in stream]
        validate_rows(rows, events, json.loads((original_dir / 'replay.json').read_text()))
        print('STYLE_TRACE_NEUTRAL', name, flush=True)
        return dict(name=name, signature=original, selectedRounds=2)

    with ThreadPoolExecutor(max_workers=2) as pool:
        units = list(pool.map(run, jobs))
    if observer_identity(args.classes) != observer: raise ValueError('Observer changed during pilot')
    with (args.output / 'pilot-report.json').open('x') as stream:
        json.dump(dict(excludedFromEstimation=True, observer=observer, units=units), stream, indent=2)
        stream.write('\n')


if __name__ == '__main__':
    main()
