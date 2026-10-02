"""Verify and compare the complete predeclared C2 Map5 target arm."""
import argparse
import hashlib
import json
from pathlib import Path
import sys
import time
import zipfile

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
sys.path.insert(0, str(Path(__file__).resolve().parent))
sys.path.insert(0, str(ROOT / 'docs/j/gate4-c1'))
from c2_metrics import series_totals, validate_pair_manifests  # noqa: E402
from gate4_pair_core import paired_rate_delta  # noqa: E402
from tools.refstats.full_match import verify  # noqa: E402
from tools.refstats.gate4_match_metrics import measure_series  # noqa: E402
from tools.refstats.gate4_control import validate_manifest  # noqa: E402

PLANNER = 'engine/src/main/java/io/github/unofficialret3/cssim/engine/economy/BuyPlanner.java'


def sha256(path):
    """Identify exact frozen bytes."""
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def runtime_identity(baseline, candidate, old, new, expected):
    """Require reviewed executable hashes and only the declared class/input delta."""
    changed = []
    if set(old['jars']) != set(new['jars']) or set(old['jars']) != set(expected):
        raise ValueError('C2 jar set changed')
    for name in sorted(old['jars']):
        before, after = baseline / 'lib' / name, candidate / 'lib' / name
        if sha256(before) != old['jars'][name] or sha256(after) != new['jars'][name] or \
                sha256(before) != expected[name]['baselineJarSha256'] or \
                sha256(after) != expected[name]['candidateJarSha256']:
            raise ValueError('Reviewed C2 executable fingerprint drift')
        with zipfile.ZipFile(before) as a, zipfile.ZipFile(after) as b:
            left = {n for n in a.namelist() if n.endswith(('.class', '.json'))}
            right = {n for n in b.namelist() if n.endswith(('.class', '.json'))}
            if left != right:
                raise ValueError('C2 executable class/JSON set changed')
            delta = [n for n in sorted(left) if a.read(n) != b.read(n)]
            if delta != expected[name]['changedClassOrJsonEntries']:
                raise ValueError('C2 class/JSON delta differs from reviewed runtime')
            changed.extend(delta)
    if changed != ['io/github/unofficialret3/cssim/engine/economy/BuyPlanner.class']:
        raise ValueError('C2 changes undeclared runtime behavior')


def ready(directory):
    """Wait only for the producer's complete Java and independent Python evidence."""
    files = ('cohort/verification.json', 'cohort/signatures.json', 'python-verification.json')
    try:
        for name in files:
            json.loads((directory / name).read_text())
    except (FileNotFoundError, json.JSONDecodeError):
        return False
    return True


def load_arm(directory, arm):
    """Reverify every complete unit and exact original replay/statistic signature."""
    cohort = directory / 'cohort'
    checked = json.loads((cohort / 'verification.json').read_text())
    signatures = json.loads((cohort / 'signatures.json').read_text())
    independent = json.loads((directory / 'python-verification.json').read_text())
    if checked != dict(serialParallelIdentical=True, oneTickReplayIdentical=True,
                       series=arm['count'], aborts=0) or len(signatures) != arm['count'] or \
            len(independent) != arm['count'] or len(list(cohort.glob('series-*'))) != arm['count']:
        raise ValueError('Incomplete, aborted or unverified C2 arm')
    results = []
    for index, signature in enumerate(signatures, 1):
        unit = cohort / f'series-{index:04d}'
        if signature['seed'] != arm['firstSeed'] + index - 1 or signature['aborted'] or \
                sha256(unit / 'replay.json') != signature['replayHash']:
            raise ValueError('C2 unit seed/abort/replay identity mismatch')
        raw = (unit / 'java-statistics.json').read_bytes()
        if hashlib.sha256(raw[:-1] if raw.endswith(b'\n') else raw).hexdigest() != signature['statisticsHash']:
            raise ValueError('C2 canonical Java statistics identity mismatch')
        validated = verify(unit, include_rounds=True)
        if validated['eventHash'] != signature['eventHash'] or \
                {k: v for k, v in validated.items() if k != 'verifiedRounds'} != independent[unit.name]:
            raise ValueError('C2 independent event/metric identity mismatch')
        replay = json.loads((unit / 'replay.json').read_text())
        played = {replay['setup']['mapPool'][r['context']['mapIndex']]['mapId']
                  for r in validated['verifiedRounds']}
        if played != {arm['forceMap']}:
            raise ValueError('C2 target unit played an undeclared map')
        facts = measure_series(unit)
        loadouts = json.loads((unit / 'round-loadouts.json').read_text())
        totals = series_totals(validated['verifiedRounds'], facts['rounds'], loadouts['rounds'])
        results.append(dict(seed=signature['seed'], totals=totals, inputs={name: sha256(unit / name)
                            for name in ('events.jsonl.gz', 'round-loadouts.json', 'replay.json',
                                         'java-statistics.json')}))
    return results


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('manifest', type=Path)
    parser.add_argument('baseline', type=Path)
    parser.add_argument('candidate', type=Path)
    parser.add_argument('output', type=Path)
    parser.add_argument('--mechanism', type=Path, required=True)
    parser.add_argument('--wait', action='store_true')
    args = parser.parse_args()
    if args.output.exists():
        raise FileExistsError(args.output)
    manifest = json.loads(args.manifest.read_text())
    arms = validate_manifest(manifest)
    arm = next(a for a in arms if a['name'] == 'map5-bo1')
    if arm['count'] != 500 or arm['bestOf'] != 1 or arm['forceMap'] != 'Map5':
        raise ValueError('C2 target budget/context differs from comparison card')
    baseline, candidate = args.baseline / arm['name'], args.candidate / arm['name']
    sources = [Path(__file__), Path(__file__).with_name('c2_metrics.py'),
               ROOT / 'docs/j/gate4-c1/gate4_pair_core.py', ROOT / 'tools/refstats/full_match.py',
               ROOT / 'tools/refstats/gate4_match_metrics.py', ROOT / 'tools/refstats/gate4_control.py',
               args.manifest, args.mechanism]
    frozen = {str(p.resolve()): sha256(p) for p in sources}
    while not ready(baseline) or not ready(candidate):
        if not args.wait:
            raise ValueError('Both complete C2 arms are required')
        time.sleep(30)
    old = json.loads((baseline / 'manifest.json').read_text())
    new = json.loads((candidate / 'manifest.json').read_text())
    validate_pair_manifests(old, new, arm, manifest['pool'])
    mechanism = json.loads(args.mechanism.read_text())
    if old['sourceSha256'][PLANNER] != mechanism['plannerSourceSha256']['baseline'] or \
            new['sourceSha256'][PLANNER] != mechanism['plannerSourceSha256']['candidate']:
        raise ValueError('C2 planner source differs from reviewed mechanism')
    runtime_identity(baseline, candidate, old, new, mechanism['runtimeDelta'])
    before, after = load_arm(baseline, arm), load_arm(candidate, arm)
    if [r['seed'] for r in before] != [r['seed'] for r in after]:
        raise ValueError('C2 seed pairing differs')
    endpoints = {name: paired_rate_delta([(a['totals'][name], b['totals'][name])
                 for a, b in zip(before, after)]) for name in before[0]['totals']}
    primary = ('ctSurvival', 'defuseGivenPlant')
    passed = all(endpoints[k]['ci95'] is not None and endpoints[k]['ci95'][0] > 0 for k in primary)
    if frozen != {str(p.resolve()): sha256(p) for p in sources}:
        raise ValueError('C2 analysis source/manifest/mechanism drift')
    runtime_identity(baseline, candidate, old, new, mechanism['runtimeDelta'])
    report = dict(schemaVersion=1, scope='Complete predeclared Map5 target only',
                  manifestSha256=sha256(args.manifest), analysisSha256=frozen,
                  mechanismSha256=sha256(args.mechanism), primaryEndpoints=list(primary),
                  targetPass=passed, candidatePromoted=False,
                  remaining='Other-map/BO3 nonregression, validation and confirmation untested',
                  baselineManifestSha256=sha256(baseline / 'manifest.json'),
                  candidateManifestSha256=sha256(candidate / 'manifest.json'), endpoints=endpoints,
                  pairedInputs=[dict(seed=a['seed'], baseline=a['inputs'], candidate=b['inputs'])
                                for a, b in zip(before, after)])
    with args.output.open('x') as stream:
        stream.write(json.dumps(report, sort_keys=True, indent=2) + '\n')
    print('C2_TARGET_READY', sha256(args.output), 'targetPass', passed, flush=True)


if __name__ == '__main__':
    main()
