# tools/refstats — reference-statistics pipeline (roadmap D6)

Not implemented yet. This file records what belongs here so the reference in
[`data/reference/README.md`](../../data/reference/README.md) is not dangling.

The contract that governs everything below is `data/reference/README.md`. Read it first;
the rules there (tier gates, the two calibration levels, the conditioning rule, the
provenance requirements) are what these scripts exist to enforce.

## Planned contents

| File | Purpose |
|---|---|
| `extract_demos.py` | CS2 `.dem` → the neutral event schema (`rounds`/`shots`/`kills`/`damages`/`players`), via `demoparser2` |
| `extract_sim.py` | reads `batch --events-out DIR` (already implemented: `EventExport` writes `rounds`/`kills`/`damages`/`players`/`shots` CSVs plus `source.json`) and normalises it for `metrics.py` |
| `metrics.py` | **The single metric implementation.** Both sides go through it, so the definitions in the contract's §5 exist exactly once in executable form |
| `fit_duel_model.py` | Level A: fit `DuelModel`'s closed-form functions against demo-measured conditional rates, no simulation run involved |
| `test_golden.py` | `metrics.py` over a sim export must equal `batch`'s own report within tolerance. This is what catches definition drift |

## Why Python and not Java

The maintained CS2 demo parsers are Rust/Python/Go. `engine` must keep zero dependencies
(`CLAUDE.md`, roadmap Teil 2), so a parser would live under `tools/` regardless of
language — a Java port would buy only the port. `batch`'s existing Java aggregation is
not replaced; it is pinned to `metrics.py` by the golden test.

## Fitting rules already decided

- **Movement:** `DuelModel.missChance`'s ladder is what gets fitted; `movementPenalty`
  (feeding `tAim`) stays fixed. A demo only constrains the two ladders' combined effect,
  so one had to be pinned. See `DECISIONS.md`, 2026-09-08.
- **Attribute anchor:** a tier-1 professional is `aim = rifling = awping = 80`, giving
  `effectiveAim` 0.736 for rifles/SMGs and 0.800 for pistols. Every target row whose fit
  depends on this must repeat it in `anchorAssumption`, and Block Q re-checks it.

## Data handling

Raw `.dem` files and bulk parsed events go to `generated/` (already gitignored) and are
never committed or redistributed. What enters the repository is the manifest, these
scripts, and the aggregated `data/reference/targets.v*.json`.
