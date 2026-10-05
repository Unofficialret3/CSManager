"""Schedule immutable producers in chunks, preserving full unit verification."""
import argparse
from concurrent.futures import ThreadPoolExecutor, ProcessPoolExecutor, as_completed
from contextlib import contextmanager
import importlib.util
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
from threading import Event
import time
from batch_units import package_series, recover_raw_batches
from revised_campaign import validate_campaign
from schedule_core import missing_ranges

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / 'docs/j/gate4-sweeps'))


def load(name, path):
    """Import existing frozen checks without editing their sources."""
    spec = importlib.util.spec_from_file_location(name, ROOT / path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


SWEEP = load('frozen_sweep', 'docs/j/gate4-sweeps/run-campaign.py')
STYLE = load('frozen_style', 'docs/j/gate4-style/style_capture.py')


def checked(mode, unit, arm, index, pool):
    """Use unchanged independent verification for a normalized single unit."""
    return (SWEEP.check_unit if mode == 'attribute' else STYLE.checked)(unit, arm, index, pool)


def check_retained(job):
    """Revalidate one independent unit in an isolated Python process."""
    mode, output, arm, index, pool = job
    parent = Path(output) / arm['name']
    facts = checked(mode, parent / f'unit-{index+1:04d}', arm, index, pool)
    if facts != json.loads((parent / f'verified-{index+1:04d}.json').read_text()):
        raise ValueError('Retained unit drift: ' + str(parent))
    return arm['name'], index


@contextmanager
def owner_lock(output):
    """Fail on any competing or unaudited stale owner."""
    lock = output / 'owner.lock'
    with lock.open('x') as stream:
        stream.write(str(os.getpid()) + '\n')
    try:
        yield
    finally:
        lock.unlink()


def main():
    """Capture the complete approved card; parallelize only independent units."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('mode', choices=('attribute', 'style'))
    parser.add_argument('manifest', type=Path)
    parser.add_argument('output', type=Path)
    parser.add_argument('--runtime', type=Path, default=ROOT / 'generated/gate4-sweep-campaign')
    parser.add_argument('--pilots', type=Path, default=ROOT / 'generated/gate4-style-pilot')
    parser.add_argument('--workers', type=int, default=2)
    parser.add_argument('--batch-size', type=int, default=50)
    args = parser.parse_args()
    if not 1 <= args.workers <= 4 or not 1 <= args.batch_size <= 1000:
        raise ValueError('Require workers 1..4 and batch size 1..1000')
    plan = json.loads(args.manifest.read_text())
    arms = (validate_campaign if args.mode == 'attribute' else STYLE.validate_inventory)(plan)
    output = args.output.resolve()
    output.mkdir(exist_ok=True, parents=True)
    runtime = args.runtime.resolve() if args.mode == 'attribute' else output

    def freeze():
        if args.mode == 'attribute':
            SWEEP.freeze(runtime, ROOT / 'docs/j/gate4-sweeps/campaign.json')
        else:
            STYLE.freeze(args.pilots.resolve(), output, args.manifest)
        if any(SWEEP.sha(path) != digest for path, digest in scheduler['sourceSha256'].items()):
            raise ValueError('Frozen batch scheduler/card drift')

    sources = [Path(__file__), Path(__file__).with_name('batch_units.py'),
               Path(__file__).with_name('schedule_core.py'), Path(__file__).with_name('revised_campaign.py'),
               args.manifest]
    scheduler = dict(schemaVersion=1, mode=args.mode, workers=args.workers, batchSize=args.batch_size,
        sourceSha256={str(p.resolve()): SWEEP.sha(p) for p in sources},
        runtime=str(runtime), completeBudget=sum(a['count'] for a in arms),
        unit='One serial live/replay series; persistent JVM per chunk; original raw batch retained')
    metadata = output / 'batch-scheduler-manifest.json'
    with owner_lock(output):
        freeze()
        scheduler['runtimeManifestSha256'] = SWEEP.sha(runtime / (
            'runtime-manifest.json' if args.mode == 'attribute' else 'capture-runtime-manifest.json'))
        if metadata.exists():
            if json.loads(metadata.read_text()) != scheduler:
                raise ValueError('Batch scheduler identity differs on resume')
        else:
            metadata.write_text(json.dumps(scheduler, sort_keys=True, indent=2) + '\n')
        if args.mode == 'style':
            STYLE.verify_pilots(args.pilots.resolve(), plan['pool'])
        recover_raw_batches(output, arms, plan['pool'],
                            lambda unit, arm, index, pool: checked(args.mode, unit, arm, index, pool))
        jobs = []
        retained = {a['name']: set() for a in arms}
        for arm in arms:
            parent = output / arm['name']
            parent.mkdir(exist_ok=True)
            for record in sorted(parent.glob('verified-*.json')):
                index = int(record.stem[9:]) - 1
                if not 0 <= index < arm['count']:
                    raise ValueError('Out-of-inventory record')
                jobs.append((args.mode, str(output), arm, index, plan['pool']))
        with ProcessPoolExecutor(max_workers=args.workers) as pool:
            for count, (name, index) in enumerate(pool.map(check_retained, jobs, chunksize=8), 1):
                retained[name].add(index)
                if count % 100 == 0:
                    print('BATCH_REVERIFIED', count, '/', len(jobs), flush=True)
        stopped = Event()
        batches = output / 'batches'
        batches.mkdir(exist_ok=True)

        def capture(arm):
            try:
                parent = output / arm['name']
                # Reconcile complete orphans; never silently overwrite partial evidence.
                for index in range(arm['count']):
                    unit = parent / f'unit-{index+1:04d}'
                    if unit.exists() and index not in retained[arm['name']]:
                        facts = checked(args.mode, unit, arm, index, plan['pool'])
                        with (parent / f'verified-{index+1:04d}.json').open('x') as stream:
                            json.dump(facts, stream, sort_keys=True, indent=2)
                        retained[arm['name']].add(index)
                for first, count in missing_ranges(arm['count'], retained[arm['name']], args.batch_size):
                    if stopped.is_set() or (output / 'stop-after-batch').exists():
                        return
                    if shutil.disk_usage(output).free < 15 * 1024**3:
                        raise RuntimeError('Less than 15 GiB free; all evidence retained')
                    freeze()
                    batch = batches / f'{arm["name"]}-{first+1:04d}-{time.time_ns()}'
                    command = ['java', '-Xmx512m', '-cp', f'{runtime}/classes:{runtime}/lib/*',
                        'io.github.unofficialret3.cssim.batch.Gate4' + ('SweepBatch' if args.mode == 'attribute' else 'StyleBatch'),
                        str(batch), str(arm['firstSeed'] + first), str(count), plan['pool'],
                        str(arm['bestOf']), arm['forceMap']]
                    command += [arm['skill'], str(arm['value']), arm['scope']] if args.mode == 'attribute' else [arm['style']]
                    emitted = 0
                    with batch.with_suffix('.log').open('x') as log:
                        process = subprocess.Popen(command, cwd=ROOT, stdout=subprocess.PIPE,
                            stderr=log, text=True)
                        # Even when another worker fails, finish and verify this active chunk.
                        failure = None
                        try:
                            for line in process.stdout:
                                log.write(line)
                                log.flush()
                                signature = json.loads(line)
                                index = first + emitted
                                if emitted >= count or signature['seed'] != arm['firstSeed'] + index:
                                    raise ValueError('Unexpected batch signature or seed')
                                unit = package_series(batch, emitted+1, parent / f'unit-{index+1:04d}')
                                facts = checked(args.mode, unit, arm, index, plan['pool'])
                                freeze()
                                with (parent / f'verified-{index+1:04d}.json').open('x') as stream:
                                    json.dump(facts, stream, sort_keys=True, indent=2)
                                    stream.write('\n')
                                emitted += 1
                                print('BATCH_VERIFIED', arm['name'], index+1, '/', arm['count'], flush=True)
                        except BaseException as error:
                            stopped.set()
                            failure = error
                            # Drain exports so the active serial match can finish even on failure.
                            for line in process.stdout:
                                log.write(line)
                        status = process.wait()
                        if failure is not None:
                            raise failure
                    if status or emitted != count:
                        raise RuntimeError(f'Batch failed; evidence retained: {batch}, status={status}')
            except BaseException:
                stopped.set()
                raise

        with ThreadPoolExecutor(max_workers=args.workers) as pool:
            for future in as_completed([pool.submit(capture, arm) for arm in arms]):
                future.result()
        freeze()
        complete = sum(len(list((output / a['name']).glob('verified-*.json'))) for a in arms)
        if complete != sum(a['count'] for a in arms):
            print('BATCH_CAPTURE_STOPPED', complete, flush=True)
        else:
            print('BATCH_CAPTURE_COMPLETE', complete, flush=True)


if __name__ == '__main__':
    main()
