"""Run resumable, frozen full-match sweep units without reducing the declared budget."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
from campaign import build_campaign
from tools.refstats.full_match import verify
from tools.refstats.gate4_match_metrics import measure_series
from tools.refstats.run_match_acceptance import frozen_content


def sha(path):
    """Hash exact artifact bytes."""
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def reviewed_identity(pilot, jars, helper, content, java):
    """Reject executable/content/helper drift from the exact compatibility pilot."""
    expected = {Path(k).name: v for k, v in pilot['runtimeSha256'].items()}
    if jars != expected or helper != pilot['sourceSha256']['docs/j/gate4-sweeps/Gate4SweepBatch.java'] or \
            content != pilot['contentSha256'] or java != pilot['javaVersion'].strip():
        raise ValueError('Sweep runtime differs from reviewed compatibility pilot')


def freeze(output, manifest):
    """Require an immutable runtime, full campaign, analysis and data on resume."""
    sources = ['docs/j/gate4-sweeps/Gate4SweepBatch.java', 'docs/j/gate4-sweeps/campaign.py',
               'docs/j/gate4-sweeps/run-campaign.py', 'tools/refstats/full_match.py',
               'tools/refstats/run_match_acceptance.py', 'tools/refstats/gate4_match_metrics.py',
               'data/calibration/2026-09-29-gate4/SWEEP-PILOT.json.txt']
    sources += [str(p.relative_to(ROOT)) for base in ('engine/src/main', 'batch/src/main')
                for p in sorted((ROOT / base).rglob('*.java'))]
    facts = dict(manifestSha256=sha(manifest), contentSha256=frozen_content(ROOT),
                 sourceSha256={p: sha(ROOT / p) for p in sources},
                 java=subprocess.run(['java', '-version'], capture_output=True, text=True,
                                     check=True).stderr.strip())
    pilot = json.loads((ROOT / 'data/calibration/2026-09-29-gate4/SWEEP-PILOT.json.txt').read_text())
    jar_dir = output / 'lib' if (output / 'runtime-manifest.json').exists() else ROOT / 'batch/build/install/batch/lib'
    reviewed_identity(pilot, {p.name: sha(p) for p in jar_dir.glob('*.jar')},
                      facts['sourceSha256']['docs/j/gate4-sweeps/Gate4SweepBatch.java'],
                      facts['contentSha256'], facts['java'])
    target = output / 'runtime-manifest.json'
    if target.exists():
        old = json.loads(target.read_text())
        if any(old[k] != v for k, v in facts.items()):
            raise ValueError('Sweep manifest/source/content/Java drift')
        current = {str(p.relative_to(output)): sha(p) for d in ('lib', 'classes')
                   for p in sorted((output / d).rglob('*')) if p.is_file()}
        if current != old['runtimeSha256']:
            raise ValueError('Sweep executable drift')
        return
    output.mkdir(parents=True, exist_ok=True)
    shutil.copytree(ROOT / 'batch/build/install/batch/lib', output / 'lib')
    (output / 'classes').mkdir()
    subprocess.run(['javac', '-cp', str(output / 'lib/*'), '-d', str(output / 'classes'),
                    str(ROOT / sources[0])], cwd=ROOT, check=True)
    facts['runtimeSha256'] = {str(p.relative_to(output)): sha(p) for d in ('lib', 'classes')
                             for p in sorted((output / d).rglob('*')) if p.is_file()}
    facts['sourceCommit'] = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip()
    target.write_text(json.dumps(facts, sort_keys=True, indent=2) + '\n')


def validate_equipment(snapshot):
    """Reject malformed inventory values before the exact round/player join."""
    if snapshot.get('schemaVersion') != 1:
        raise ValueError('Unsupported sweep equipment schema')
    for round_ in snapshot['rounds']:
        for player in round_['players']:
            if type(player['armor']) is not int or not 0 <= player['armor'] <= 100 or \
                    not isinstance(player['primary'], str) or \
                    player['primaryCategory'] not in ('', 'PISTOL', 'SMG', 'RIFLE', 'SNIPER') or \
                    bool(player['primary']) != bool(player['primaryCategory']):
                raise ValueError('Malformed sweep equipment value')


def check_unit(unit, arm, index, pool):
    """Reconcile exact protocol, seed, events, Java statistics and canonical replay."""
    protocol = json.loads((unit / 'protocol.json').read_text())
    expected = dict(schemaVersion=1, firstSeed=arm['firstSeed'] + index, count=1,
                    bestOf=arm['bestOf'], forceMap=arm['forceMap'], skill=arm['skill'],
                    value=arm['value'], scope=arm['scope'], pool=pool)
    if protocol != expected:
        raise ValueError('Sweep unit protocol mismatch')
    series = unit / 'series-0001'
    signature = json.loads((series / 'signature.json').read_text())
    validate_equipment(json.loads((series / 'round-loadouts.json').read_text()))
    checked = verify(series)
    measured = measure_series(series)
    if checked['eventHash'] != measured['eventHash']:
        raise ValueError('Sweep metric/event identity mismatch')
    raw = (series / 'java-statistics.json').read_bytes()
    if signature['aborted'] or signature['seed'] != expected['firstSeed'] or \
            signature['eventHash'] != checked['eventHash'] or \
            signature['replayHash'] != sha(series / 'replay.json') or \
            signature['statisticsHash'] != hashlib.sha256(raw.rstrip(b'\n')).hexdigest():
        raise ValueError('Sweep evidence identity mismatch')
    return dict(signature=signature, verified=checked, metricRounds=measured['rounds'],
                rawSha256={name: sha(series / name) for name in
                           ('events.jsonl.gz', 'java-statistics.json', 'replay.json', 'round-loadouts.json')})


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('manifest', type=Path)
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    plan = json.loads(args.manifest.read_text())
    if plan != build_campaign():
        raise ValueError('Campaign differs from complete declared protocol')
    output = args.output.resolve()
    freeze(output, args.manifest)
    # Finish Composure first; all remaining curves stay queued at their full budget.
    arms = sorted(plan['arms'], key=lambda a: (a['axis'] != 'COMPOSURE', a['axis'], a['forceMap'] == '-', a['forceMap'], a['value']))
    for arm in arms:
        target = output / arm['name']
        target.mkdir(exist_ok=True)
        for index in range(arm['count']):
            freeze(output, args.manifest)
            unit = target / f'unit-{index + 1:04d}'
            record = target / f'verified-{index + 1:04d}.json'
            if record.exists():
                if json.loads(record.read_text()) != check_unit(unit, arm, index, plan['pool']):
                    raise ValueError('Retained sweep unit drift')
                continue
            if shutil.disk_usage(output).free < 15 * 1024 ** 3:
                raise RuntimeError('Sweep pauses with all evidence retained: less than 15 GiB free')
            if unit.exists():
                # A complete orphan can be reconciled. Partial evidence is retained and fails closed.
                if not (unit / 'series-0001/signature.json').exists():
                    raise RuntimeError(f'Incomplete retained sweep unit requires audit: {unit}')
            else:
                command = ['java', '-Xmx512m', '-cp', f'{output}/classes:{output}/lib/*',
                           'io.github.unofficialret3.cssim.batch.Gate4SweepBatch', str(unit),
                           str(arm['firstSeed'] + index), '1', plan['pool'], str(arm['bestOf']),
                           arm['forceMap'], arm['skill'], str(arm['value']), arm['scope']]
                with (target / f'java-{index + 1:04d}.log').open('x') as log:
                    subprocess.run(command, cwd=ROOT, stdout=log, stderr=subprocess.STDOUT, check=True)
            result = check_unit(unit, arm, index, plan['pool'])
            freeze(output, args.manifest)
            with record.open('x') as stream:
                stream.write(json.dumps(result, sort_keys=True, indent=2) + '\n')
            print('SWEEP_VERIFIED', arm['name'], index + 1, '/', arm['count'], flush=True)
    print('SWEEP_CAMPAIGN_COMPLETE', plan['totalSeries'], flush=True)


if __name__ == '__main__':
    main()
