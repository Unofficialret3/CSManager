"""Package unchanged multi-series Java exports without discarding source evidence."""
import json
from pathlib import Path
import shutil


def recover_raw_batches(output, arms, pool, checker):
    """Reconcile every prior raw export; reject partial or conflicting origins."""
    output = Path(output)
    for batch in sorted((output / 'batches').glob('*')):
        if not batch.is_dir():
            continue
        if not (batch / 'protocol.json').is_file():
            raise ValueError('Partial raw batch requires audit: ' + str(batch))
        protocol = json.loads((batch / 'protocol.json').read_text())
        if type(protocol.get('count')) is not int or protocol['count'] < 1 or type(
                protocol.get('firstSeed')) is not int:
            raise ValueError('Invalid raw batch range')
        matches = []
        for arm in arms:
            first = protocol['firstSeed'] - arm['firstSeed']
            expected = dict(schemaVersion=1, firstSeed=protocol['firstSeed'], count=protocol['count'],
                            bestOf=arm['bestOf'], forceMap=arm['forceMap'], pool=pool)
            expected.update(dict(style=arm['style']) if 'style' in arm else
                            dict(skill=arm['skill'], value=arm['value'], scope=arm['scope']))
            if expected == protocol and 0 <= first and first + protocol['count'] <= arm['count']:
                matches.append((arm, first))
        if len(matches) != 1:
            raise ValueError('Raw batch has no unique declared arm: ' + str(batch))
        arm, first = matches[0]
        expected_series = {f'series-{i+1:04d}' for i in range(protocol['count'])}
        actual_series = {p.name for p in batch.glob('series-*') if p.is_dir()}
        if actual_series != expected_series:
            raise ValueError('Partial or undeclared raw batch series require audit: ' + str(batch))
        parent = output / arm['name']
        parent.mkdir(exist_ok=True)
        for ordinal in range(1, protocol['count']+1):
            index = first + ordinal - 1
            unit = parent / f'unit-{index+1:04d}'
            origin = dict(batch=str(batch.resolve()), ordinal=ordinal, originalProtocol=protocol)
            if unit.exists():
                if not (unit / 'batch-origin.json').exists() or json.loads(
                        (unit / 'batch-origin.json').read_text()) != origin:
                    raise ValueError('Conflicting duplicate raw batch origin: ' + str(unit))
                original = batch / f'series-{ordinal:04d}'
                copied = unit / 'series-0001'
                if not (original / 'signature.json').is_file() or {
                        p.name for p in original.iterdir() if p.is_file()} != {
                        p.name for p in copied.iterdir() if p.is_file()} or any(
                        p.read_bytes() != (copied / p.name).read_bytes()
                        for p in original.iterdir() if p.is_file()):
                    raise ValueError('Raw batch differs from packaged evidence: ' + str(unit))
            else:
                package_series(batch, ordinal, unit)
            facts = checker(unit, arm, index, pool)
            record = parent / f'verified-{index+1:04d}.json'
            if record.exists():
                if json.loads(record.read_text()) != facts:
                    raise ValueError('Recovered record differs from raw evidence')
            else:
                with record.open('x') as stream:
                    json.dump(facts, stream, sort_keys=True, indent=2)
                    stream.write('\n')


def package_series(batch, ordinal, target):
    """Copy one complete series into the existing single-unit verification schema.

    Raw batch exports and their original protocol remain available for audit.
    The staging directory is retained if copying fails; no partial unit is published.
    """
    batch, target = Path(batch), Path(target)
    protocol = json.loads((batch / 'protocol.json').read_text())
    if type(ordinal) is not int or not 1 <= ordinal <= protocol['count']:
        raise ValueError('Series ordinal outside declared batch')
    series = batch / f'series-{ordinal:04d}'
    required = ('signature.json', 'events.jsonl.gz', 'replay.json',
                'java-statistics.json', 'round-loadouts.json')
    if not all((series / name).is_file() for name in required):
        raise ValueError('Partial batch series retained: ' + str(series))
    seed = protocol['firstSeed'] + ordinal - 1
    if json.loads((series / 'signature.json').read_text())['seed'] != seed:
        raise ValueError('Batch signature seed differs from original protocol')
    if target.exists():
        raise FileExistsError(target)
    staging = target.with_name(target.name + '.pending')
    staging.mkdir()
    (staging / 'protocol.json').write_text(json.dumps(dict(protocol, firstSeed=seed, count=1),
                                                    sort_keys=True, indent=2) + '\n')
    (staging / 'batch-origin.json').write_text(json.dumps(dict(batch=str(batch.resolve()),
        ordinal=ordinal, originalProtocol=protocol), sort_keys=True, indent=2) + '\n')
    shutil.copytree(series, staging / 'series-0001')
    staging.rename(target)
    return target
