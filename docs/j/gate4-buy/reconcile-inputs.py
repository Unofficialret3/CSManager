"""Bind budget evidence to previously retained post-buy state and original Java signatures."""
import argparse
import gzip
import hashlib
import json
from pathlib import Path


def sha256(path):
    """Identify exact retained artifact bytes."""
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def rows(path):
    """Reject duplicate arm/unit identities in either retained ledger."""
    with gzip.open(path, 'rt', encoding='utf-8') as stream:
        records = [json.loads(line) for line in stream]
    indexed = {(r['arm'], r['index']): r for r in records}
    if len(indexed) != len(records):
        raise ValueError('Duplicate retained input identity')
    return indexed


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('report', type=Path)
    parser.add_argument('budget_inputs', type=Path)
    parser.add_argument('prior_inputs', type=Path)
    parser.add_argument('control', type=Path)
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    report = json.loads(args.report.read_text())
    if sha256(args.budget_inputs) != report['inputLedgerSha256']:
        raise ValueError('Budget report/input identity mismatch')
    current, prior = rows(args.budget_inputs), rows(args.prior_inputs)
    if set(current) != set(prior):
        raise ValueError('Original post-buy population identity mismatch')
    signatures = {}
    for arm in report['arms']:
        signatures[arm] = json.loads((args.control / arm / 'cohort/signatures.json').read_text())
    for (arm, index), entry in current.items():
        if any(entry[k] != prior[arm, index][k] for k in ('seed', 'eventHash', 'postBuySha256')):
            raise ValueError('Original post-buy input differs from budget input')
        expected = signatures[arm][index - 1]
        if any(entry[k] != expected[k] for k in ('seed', 'eventHash', 'replayHash')):
            raise ValueError('Original control signature mismatch')
        directory = args.control / arm / 'cohort' / f'series-{index:04d}'
        for name, key in (('events.jsonl.gz', 'eventsSha256'), ('round-loadouts.json', 'postBuySha256'),
                          ('replay.json', 'replayHash')):
            if sha256(directory / name) != entry[key]:
                raise ValueError('Input bytes differ from retained budget ledger')
        raw = (directory / 'java-statistics.json').read_bytes()
        canonical = raw[:-1] if raw.endswith(b'\n') else raw
        if hashlib.sha256(canonical).hexdigest() != expected['statisticsHash']:
            raise ValueError('Original canonical Java statistics identity mismatch')
    output = dict(schemaVersion=1, series=len(current), exactOriginalPostBuy=True,
                  exactOriginalEventReplayStatistics=True, reportSha256=sha256(args.report),
                  budgetInputLedgerSha256=sha256(args.budget_inputs),
                  priorPostLossInputLedgerSha256=sha256(args.prior_inputs),
                  verificationSourceSha256=sha256(Path(__file__)))
    with args.output.open('x') as stream:
        stream.write(json.dumps(output, sort_keys=True, indent=2) + '\n')
    print('ORIGINAL_BUDGET_INPUTS_VERIFIED', len(current), sha256(args.output))


if __name__ == '__main__':
    main()
