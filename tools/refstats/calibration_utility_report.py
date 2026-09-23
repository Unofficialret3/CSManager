"""Publish H5 utility/timing evidence and deterministic replay checks beside the G report."""
import argparse
import csv
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import zipfile
from .calibration_reference import file_hash, select
from .cohort import TABLES, merge_match
from .extract_sim import load
from .utility_diagnostics import timings, utility
from .calibration_sweeps import paired_endpoint


def reference_timings(reference, neutral):
    """Reuse the audited eligible round IDs and verify the exact neutral input bytes."""
    manifest_path = Path(reference['manifest'])
    if file_hash(manifest_path) != reference['manifestSha256']:
        raise ValueError('Reference manifest changed')
    manifest = json.loads(manifest_path.read_text())
    hashes = {r['demoSha256']: r['neutralHashes'] for r in reference['inputIntegrity']}
    merged = {name: [] for name in TABLES}
    for match in manifest['matches']:
        parts = []
        for demo in manifest['demos']:
            if demo['matchId'] != match['matchId']:
                continue
            root = neutral/demo['sha256']
            for name, expected in hashes[demo['sha256']].items():
                if file_hash(root/(name+'.csv')) != expected:
                    raise ValueError('Reference neutral input changed')
            parts.append(load(root))
        data, _ = merge_match(parts, match)
        ids = next(m['rounds'] for m in reference['matches'] if m['matchId'] == match['matchId'])
        chosen = select(data, ids)
        for table in TABLES:
            merged[table].extend(chosen[table])
    if len(merged['rounds']) != reference['rounds']:
        raise ValueError('Eligible reference denominator changed')
    return timings(merged)


def replay_checks(sweeps):
    """Require identical all-80 event streams across independent sweeps of the same setup."""
    curves = json.loads((sweeps/'curves.json').read_text())
    baselines, comparisons = {}, 0
    for curve in curves:
        if curve['skill'] in ('AWPING', 'DISCIPLINE'):
            continue
        stem = f"{curve['map']}-{curve['side']}-{curve['skill']}"
        with (sweeps/(stem+'.csv')).open() as stream:
            rows = {row['seed']: row['event_hash'] for row in csv.DictReader(stream) if float(row['value']) == 80}
        if len(rows) != curve['endpoint']['n']:
            raise ValueError('Incomplete or duplicate all-80 seeds: '+stem)
        key = curve['map'], curve['side']
        if key in baselines:
            if rows != baselines[key]:
                raise ValueError('All-80 replay divergence: '+stem)
            comparisons += len(rows)
        else:
            baselines[key] = rows
    return dict(equal_event_hash_pairs=comparisons, scenarios=len(baselines))


def consistency_probe(root):
    """Compare the exploratory flash-score ablation, which is excluded from candidate selection."""
    results = []
    for arm in ('baseline', 'zero-flash-score'):
        rows, points = [], []
        for value in (50, 90):
            directory = root/f'{arm}-{value}'
            with (directory/'rounds.csv').open() as stream:
                samples = list(csv.DictReader(stream))
            for sample in samples:
                sample['value'] = str(value)
            rows.extend(samples)
            data = load(directory/'events')
            points.append(dict(value=value, n=len(samples),
                               wins=sum(r['winner'] == r['a_side'] for r in samples),
                               utility=utility(directory/'events', data), source=data['source']))
        results.append(dict(arm=arm, points=points, endpoint=paired_endpoint(rows)))
    return dict(arms=results, commands=json.loads((root/'commands.json').read_text()),
                interpretation='Exploratory Arena T diagnostic, not a tuning candidate. Zero base score retains candidates and noise; it is not an inventory-off switch.')


def main():
    """Add an auditable utility supplement; never rewrite a completed output file."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--run', type=Path, required=True)
    parser.add_argument('--out', type=Path, required=True)
    parser.add_argument('--neutral', type=Path, default=Path('generated/reference/cologne-mirage-v2'))
    args = parser.parse_args()
    if (args.out/'utility.json').exists():
        raise ValueError('Refusing to replace utility evidence')
    args.out.mkdir(parents=True, exist_ok=True)
    reference = json.loads((args.run/'reference.json').read_text())
    with zipfile.ZipFile(next((args.run/'sweeps/runtime/lib').glob('batch-*.jar'))) as bundle:
        frozen_configuration = {name: bundle.read(name) for name in ('ai_weights.json', 'roles.json')}
    demo = reference_timings(reference, args.neutral)
    results = json.loads((args.run/'confirmation/results.json').read_text())
    rows = []
    for result in results:
        directory = args.run/'confirmation'/f"confirmation-{Path(result['map']).stem}-{result['candidate']}"/'events'
        data = load(directory)
        rows.append(dict(map=result['map'], candidate=result['candidate'], source=data['source'],
                         timings=timings(data), utility=utility(directory, data),
                         input_hashes={p.name: file_hash(p) for p in sorted(directory.iterdir()) if p.is_file()}))
    evidence = dict(reference=demo, simulations=rows, reproducibility=replay_checks(args.run/'sweeps'),
                    source_revision=subprocess.check_output(['git', 'rev-parse', 'HEAD'], text=True).strip(),
                    working_tree_changes=subprocess.check_output(['git', 'diff', '--stat'], text=True),
                    analysis_source_hashes={str(p): file_hash(p) for p in sorted(Path('tools/refstats').glob('*.py'))},
                    workspace_inputs_at_report_time={str(p): file_hash(p) for p in [Path('data/ai_weights.json'), Path('data/roles.json'), Path('data/maps/Map1.json')]},
                    frozen_configuration_hashes={name: hashlib.sha256(value).hexdigest() for name, value in frozen_configuration.items()},
                    frozen_runtimes={str(p): file_hash(p) for p in sorted(args.run.glob('*/runtime/lib/*.jar'))})
    (args.out/'utility.json').write_text(json.dumps(evidence, indent=2, allow_nan=False)+'\n')
    probe = consistency_probe(args.run/'consistency-probe')
    (args.out/'consistency-probe.json').write_text(json.dumps(probe, indent=2, allow_nan=False)+'\n')
    inputs = args.out/'inputs'
    inputs.mkdir(exist_ok=False)
    for name in ('a.json', 'b.json', 'a-roles.json', 'b-roles.json'):
        shutil.copyfile(args.run/'sweeps'/name, inputs/name)
    for name, content in frozen_configuration.items():
        (inputs/name).write_bytes(content)
    candidates = inputs/'weight-candidates'
    candidates.mkdir()
    for path in sorted((args.run/'weight-trials').glob('training-arena_01-*/weights.json')):
        shutil.copyfile(path, candidates/(path.parent.name.removeprefix('training-arena_01-')+'.json'))
    for name in ('zero-flash-score.json', 'a-50.json', 'a-90.json'):
        shutil.copyfile(args.run/'consistency-probe'/name, inputs/name)
    text = ['# Utility and timing diagnostics', '',
            'Raw event facts from the confirmation seeds. Each row includes 10 players per round. '
            'Flash exposures can overlap; exposure counts do not measure distinct flashes, assists or effective blind uptime.', '',
            '| Map / arm | Flashes / round | Smoke / round | Enemy exposures / round | Friendly + self / round | Flash p50 / p90 (s) |',
            '|---|---:|---:|---:|---:|---|']
    for row in rows:
        u = row['utility']; p = u['per_round']; t = u['throw_seconds'].get('FLASH', {})
        text.append(f"| {row['map']} / {row['candidate']} | {p.get('flash_throws',0):.3f} | {p.get('smoke_throws',0):.3f} | {p.get('enemy_exposures',0):.3f} | {p.get('friendly_exposures',0)+p.get('self_exposures',0):.3f} | {t.get('p50')} / {t.get('p90')} |")
    text += ['', '## Shared demo/simulation distributions', '',
             'First enemy damage is an observable damage timestamp, not first sight or contact. '
             'Trade delays include only traded deaths within five seconds; rates use all deaths. '
             'Nearest-rank quantiles have explicit observation counts in `utility.json`. '
             'Timing remains geometry/tactics dependent and is excluded from weight selection.', '',
             '| Source | Opening p10 / p50 / p90 (s) | Trade delay p10 / p50 / p90 (s) | Trade 2 / 3 / 5 s (%) |',
             '|---|---|---|---|']
    for label, values in [('Demo', demo)] + [(r['map']+' / '+r['candidate'], r['timings']) for r in rows]:
        def quantiles(key):
            return ' / '.join('N/A' if values[key][q] is None else f'{values[key][q]:.3f}' for q in ('p10', 'p50', 'p90'))
        rates = ' / '.join('N/A' if v is None else f'{100*v:.2f}' for v in values['trade_rates'].values())
        text.append(f"| {label} | {quantiles('opening_seconds')} | {quantiles('traded_death_delay_seconds')} | {rates} |")
    text += ['', '## Scope and interpretation', '',
             'Flash has one consideration: for every positive weight, exp(w × log(f) / w) = f. '
             'A positive flash-weight adjustment cannot fix throw timing. Smoke has two considerations, '
             'so its relative pressure/team-support weighting is tested. No grenade effect constants are fitted '
             'from aggregate win rate or unvalidated demo exposure estimates.', '',
             'The inventory is fixed at one smoke and two flashes per player. Molotov has no AI caller; '
             'hazard-aware routing, H1b’s legacy Trade expectation, armor/economy '
             'and official-map geometry retain their own scope. Coordinated IGL calls are deliberately disabled in these controls and evaluated separately. Remaining realism gaps are not resolved '
             'by this measurement pass.', '',
             f"Replay check: {evidence['reproducibility']['equal_event_hash_pairs']:,} matching all-80 event hashes across {evidence['reproducibility']['scenarios']} map/side scenarios.", '']
    text += ['## Exploratory Consistency diagnostic', '', probe['interpretation'], '',
             '| Flash scoring | A wins at 50 | A wins at 90 | Change pp [paired 95% CI] |',
             '|---|---:|---:|---|']
    for arm in probe['arms']:
        a, b = arm['points']; e = arm['endpoint']
        text.append(f"| {arm['arm']} | {a['wins']}/{a['n']} | {b['wins']}/{b['n']} | {100*e['change']:+.2f} [{100*e['ci95'][0]:+.2f}, {100*e['ci95'][1]:+.2f}] |")
    source = probe['arms'][0]['points'][0]['source']
    text += ['', f"Seeds {source['firstSeed']}–{source['firstSeed']+source['rounds']-1} are separate from fitting/confirmation. All other skills are 80. "
             'The experiment changes the flash score on both teams; it tests the skill effect within each policy, '
             'not a policy advantage for one team. Interpret the current endpoint intervals above; '
             'an inversion in a historical run is not assumed to recur. '
             'Throw counts and overlapping blind exposures are retained in `consistency-probe.json`. '
             'Do not promote this ablation: suppressing throws does not implement useful utility timing.', '']
    (args.out/'UTILITY.md').write_text('\n'.join(text))


if __name__ == '__main__':
    main()
