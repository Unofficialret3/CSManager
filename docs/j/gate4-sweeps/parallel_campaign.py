"""Schedule the unchanged frozen sweep across independent complete-match owners."""
import argparse
from concurrent.futures import ThreadPoolExecutor, as_completed
import importlib.util
import json
from pathlib import Path
import shutil
import subprocess
import threading

HERE = Path(__file__).resolve().parent
SPEC = importlib.util.spec_from_file_location('gate4_frozen_sweep', HERE / 'run-campaign.py')
SERIAL = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(SERIAL)


def validate_workers(value):
    """Bound across-match owners without changing per-match execution."""
    if type(value) is not int or not 1 <= value <= 8:
        raise ValueError('workers must be an integer in 1..8')
    return value


def ordered_arms(arms):
    """Preserve the predeclared Composure-first queue and every arm budget."""
    return sorted(arms, key=lambda a: (a['axis'] != 'COMPOSURE', a['axis'],
                                      a['forceMap'] == '-', a['forceMap'], a['value']))


def freeze_scheduler(output, manifest, workers):
    """Bind new scheduling to the original immutable runtime, inputs and checks."""
    SERIAL.freeze(output, manifest)
    metadata = dict(schemaVersion=1, workers=validate_workers(workers),
                    sourceSha256=SERIAL.sha(Path(__file__)),
                    originalRuntimeSha256=SERIAL.sha(output / 'runtime-manifest.json'),
                    manifestSha256=SERIAL.sha(manifest),
                    unit='One serial live-plus-replay match/series; concurrency across arms only')
    path = output / 'scheduler-manifest.json'
    if path.exists():
        if json.loads(path.read_text()) != metadata:
            raise ValueError('Sweep scheduler identity drift')
    else:
        with path.open('x') as stream:
            stream.write(json.dumps(metadata, sort_keys=True, indent=2) + '\n')


def execute_arm(arm, output, manifest, pool, stop=None):
    """Own one arm directory, keeping original unit export and verification intact."""
    target = output / arm['name']
    target.mkdir(exist_ok=True)
    for index in range(arm['count']):
        if stop is not None and stop.is_set():
            return
        SERIAL.freeze(output, manifest)
        unit = target / f'unit-{index + 1:04d}'
        record = target / f'verified-{index + 1:04d}.json'
        if record.exists():
            if json.loads(record.read_text()) != SERIAL.check_unit(unit, arm, index, pool):
                raise ValueError('Retained sweep unit drift')
            continue
        if shutil.disk_usage(output).free < 15 * 1024 ** 3:
            raise RuntimeError('Sweep stops retaining all evidence: less than 15 GiB free')
        if unit.exists():
            if not (unit / 'series-0001/signature.json').exists():
                raise RuntimeError(f'Incomplete retained sweep unit requires audit: {unit}')
        else:
            command = ['java', '-Xmx512m', '-cp', f'{output}/classes:{output}/lib/*',
                       'io.github.unofficialret3.cssim.batch.Gate4SweepBatch', str(unit),
                       str(arm['firstSeed'] + index), '1', pool, str(arm['bestOf']),
                       arm['forceMap'], arm['skill'], str(arm['value']), arm['scope']]
            with (target / f'java-{index + 1:04d}.log').open('x') as log:
                subprocess.run(command, cwd=SERIAL.ROOT, stdout=log, stderr=subprocess.STDOUT, check=True)
        result = SERIAL.check_unit(unit, arm, index, pool)
        SERIAL.freeze(output, manifest)
        with record.open('x') as stream:
            stream.write(json.dumps(result, sort_keys=True, indent=2) + '\n')
        print('SWEEP_VERIFIED', arm['name'], index + 1, '/', arm['count'], flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('manifest', type=Path)
    parser.add_argument('output', type=Path)
    parser.add_argument('--workers', type=int, default=4)
    args = parser.parse_args()
    workers = validate_workers(args.workers)
    plan = json.loads(args.manifest.read_text())
    if plan != SERIAL.build_campaign():
        raise ValueError('Campaign differs from complete declared protocol')
    output = args.output.resolve()
    freeze_scheduler(output, args.manifest, workers)
    # A competing serial/scheduler owner must never share this directory.
    import os
    lock = output / 'scheduler-owner.lock'
    descriptor = os.open(lock, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(descriptor, 'w') as stream:
        stream.write(str(os.getpid()) + '\n')
    try:
        stop = threading.Event()
        with ThreadPoolExecutor(max_workers=workers) as executor:
            # Exactly one task owns each arm. Existing full evidence is rechecked.
            futures = [executor.submit(execute_arm, arm, output, args.manifest, plan['pool'], stop)
                       for arm in ordered_arms(plan['arms'])]
            try:
                for future in as_completed(futures): future.result()
            except BaseException:
                stop.set()
                for future in futures: future.cancel()
                raise
        freeze_scheduler(output, args.manifest, workers)
        print('SWEEP_CAMPAIGN_COMPLETE', plan['totalSeries'], flush=True)
    finally:
        lock.unlink()


if __name__ == '__main__': main()
