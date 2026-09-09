# Demo telemetry archive

Use this when collecting observations for current **and future** simulator work.
The older extractor remains the strict D6 comparability adapter. The archive retains
unfiltered facts, including warmup, incomplete rounds and events outside that adapter's
scope. It does not declare those observations eligible calibration targets.

Install `tools/refstats/requirements.txt` in a Python virtual environment, then run
from the repository root:

```sh
python -m tools.refstats.archive_demos generated/reference/demos \
  --out generated/reference/telemetry-v1 --resume
```

One or more files or directories are accepted. Directories are searched recursively,
all maps are accepted, identical file content is deduplicated, and each demo gets a
SHA-256-named folder. The process reports progress and continues after individual
failures, returning a nonzero exit code if any file failed. Run the same command again
to verify and reuse completed archives. Different sampling/field options require a
new output root. Incomplete folders are retained for diagnosis and explicitly refused;
choose a new root for a retry of those files. Resume hashes every CSV before reuse.

The default `--tick-step 8` records periodic samples every eight ticks, **plus every
discovered event tick and the tick immediately before it**. `--tick-step 1` requests
all ticks between the first and last event. `--tick-rate 64` declares the conversion
from ticks to seconds; it is an assumption, recorded in the archive, not auto-detected.
`--extra-field FIELD` (repeatable) adds parser-supported player/game fields. Unsupported
requested fields fail extraction rather than silently disappearing.

## Files and joins

| Output | Observations | Relevant work |
|---|---|---|
| `events/*.csv` | Every discovered event with its native fields; player position, angles, health, armor, velocity, scope/flash context; round/warmup counters | Combat damage, shot spacing, deaths/trades, bomb timings, utility activation/expiry, purchases/pickups, sounds |
| `player_ticks.csv` | XYZ, yaw/pitch, velocity, crouch/walking/scope/reload, HP/armor/helmet/kit, flash state, location name, weapon/ammo/recoil/accuracy, inventory, money/equipment/spending, spotted state | C/F/G combat and behavior, H utility, J economy and paths, Q player conditioning |
| `grenades.csv` | Parser's full projectile trajectories, independently of player sampling | H travel paths and timing |
| `player_info.csv` | Parser player identities/team information | Player joins; not authoritative multipart match-team assignment |
| `item_drops.csv` | Parser item-drop records, where present | Ancillary raw data; **not** assumed to describe every tactical weapon drop |
| `archive.json` | Input hash/size/header/build, parser and archive versions, sampling, discovered events, updated-field catalog, per-table types/counts/non-null coverage/hashes, unavailable queries | Audit, reproducibility, future field discovery |

Join event actor fields (`user_steamid`, `attacker_steamid`, etc.) to `steamid` and
absolute `tick` in player state. IDs must be loaded as strings or exact 64-bit integers;
spreadsheet floating-point conversion loses precision. `parser_row` retains original
within-event-type order; no original cross-type network order is claimed. CSV blanks
mean unavailable. Arrays/inventories use JSON inside CSV cells. Coordinate units are
native CS game units, XYZ retained; angles are parser values. `t_demo_s` is absolute
demo tick / declared tick rate, **not seconds since freeze end**.

Core event/state query failures abort the archive. Optional projectile, player-info or
item-drop query failures are listed under `unavailable`. A returned empty table means
zero returned records; it does not prove a mechanic never occurred. Non-null counts
expose columns present in the parser schema but absent in a particular recording.

## Reuse with the existing D6 pipeline

The archive can produce the same five neutral tables without the demo or installed
parser. Supply the real match provenance, just as with direct extraction:

```sh
python -m tools.refstats.extract_demos generated/reference/telemetry-v1/DEMO_SHA256 \
  --from-archive --out generated/reference/neutral-match \
  --map de_mirage --event 'EVENT NAME' --match-url 'https://MATCH_SOURCE' \
  --played-at YYYY-MM-DD --sample-kind professional
python -m tools.refstats.metrics generated/reference/neutral-match \
  --out generated/reference/neutral-match-metrics.json
```

This verifies archive checksums, checks map/tick-rate agreement, streams freeze-end
snapshots from CSV, and applies the existing round exclusions and metric definitions.
Use existing `targets`/`cohort` tooling for reference eligibility; an archive alone
makes no assertion that a recording is professional or a complete match. Multipart
files stay separate and require the existing audited cohort mapping.

## Interpretation and size

Observed behavior is not an order, intent, awareness or attribute measurement. Demo
state cannot directly establish reaction time, role disobedience or intended targets
for misses. Network spotted masks are not geometric LOS. Periodic paths do not provide
exact zone-crossing times; use dense samples and validated map geometry for that work.
Damage/hit associations, wall penetration, flash attribution and buy classifications
still require explicit analysis definitions. The D6 gates remain in force.

Integration checked on the supplied Vitality–MOUZ Mirage recording (SHA-256
`b125077bb02e251fcc31a8fefa459bdbf4c5a674ef560fac6e9ea4df4be3e1f4`):
47 tables, 515,890 player-state rows, 2,639,574 projectile rows, 10 player-info rows,
zero optional-query failures, and 22 complete rounds recovered through the neutral
adapter. Approximately 310 MB CSV at the default sampling; full-tick player state
costs more. The parser materializes each query in memory, so process demos serially.
Sampling bounds cover first through last discovered event, not unobserved recording
tails. Three requested ticks in this sample returned no player state; requested and
returned counts are recorded explicitly.

API/field reference: [demoparser upstream](https://github.com/LaihoE/demoparser).
Dependencies remain pinned to the repository's tested versions. Voice/audio is not
extracted. Keep archives under ignored `generated/`; commit code/manifests/reports.
