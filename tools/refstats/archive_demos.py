"""Archive CS2 telemetry as CSV, independently of calibration eligibility.

Run with one or more demos/directories and --out. Every demo has a content-addressed
folder; --resume verifies completed output hashes before reusing it. No fit is run.
"""
import argparse
import hashlib
import importlib.metadata
import json
import math
from pathlib import Path
import re

from .extract_demos import PARSER_VERSION

ARCHIVE_VERSION = 1
# Explicit aliases from demoparser2's field catalog, not inferred gameplay labels.
PLAYER_FIELDS = """team_num X Y Z pitch yaw velocity_X velocity_Y velocity_Z
health armor_value has_helmet has_defuser is_alive is_scoped is_walking is_defusing
is_in_reload duck_amount flash_duration flash_max_alpha last_place_name
active_weapon ammo_clip ammo_reserve balance start_balance current_equip_value
cash_spent_this_round total_cash_spent inventory shots_fired recoil_index
accuracy_penalty zoom_lvl spotted approximate_spotted_by""".split()
STATE_FIELDS = ["total_rounds_played", "is_warmup_period", "is_freeze_period"]
EVENT_CONTEXT = ["team_num", "X", "Y", "Z", "pitch", "yaw", "health", "armor_value",
                 "velocity_X", "velocity_Y", "velocity_Z", "is_scoped", "flash_duration"]


def sha256(path):
    """Hash files in bounded memory; identity never depends on their filename."""
    digest = hashlib.sha256()
    with Path(path).open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def write_json(path, value):
    """Write strict, readable metadata with a trailing newline."""
    Path(path).write_text(json.dumps(value, ensure_ascii=False, indent=2, allow_nan=False) + "\n", encoding="utf-8")


def write_frame(path, frame):
    """Preserve parser column types, encode compound cells as JSON, and inventory CSV."""
    frame = frame.copy()
    types = {name: str(dtype) for name, dtype in frame.dtypes.items()}
    for name in frame.columns:
        # pandas otherwise prints float32's short decimal, losing the original
        # binary observation when consumers reload CSV as float64.
        if frame[name].dtype.kind == 'f':
            frame[name] = frame[name].astype('float64')
        # Floating IDs have already lost precision; do not silently archive them.
        if 'steamid' in name and frame[name].dtype.kind == 'f' and frame[name].notna().any():
            raise ValueError("Floating-point Steam IDs in " + name)
        if frame[name].dtype == object:
            values = frame[name].dropna()
            if len(values) and all(isinstance(value, bool) for value in values):
                types[name] = 'bool'
            frame[name] = frame[name].map(lambda v: json.dumps(v.tolist() if hasattr(v, 'tolist') else v,
                ensure_ascii=False, allow_nan=False) if isinstance(v, (list, dict, tuple)) or hasattr(v, 'tolist') else v)
    path.parent.mkdir(parents=True, exist_ok=True)
    frame.to_csv(path, index=False, lineterminator="\n", na_rep="")
    return dict(rows=len(frame), columns=list(frame.columns), types=types,
                nonNull={k: int(v) for k, v in frame.notna().sum().items()}, sha256=sha256(path))


def sample_ticks(event_ticks, step):
    """Sample the event-bounded recording plus every event tick and its predecessor.

    Predecessors permit velocity/health changes to be inspected without treating
    a periodic sample as an exact event-time observation. Empty means no query.
    """
    ticks = sorted({int(t) for t in event_ticks if t is not None and t >= 0})
    if not ticks:
        return []
    return sorted(set(range(ticks[0], ticks[-1] + 1, step)) | set(ticks) |
                  {t - 1 for t in ticks if t > 0})


def verify_archive(directory, digest, options):
    """Reject stale, partial, changed or incompatible archives during resume."""
    path = directory / "archive.json"
    if not path.is_file():
        raise ValueError("Incomplete archive; choose a new output root: " + str(directory))
    result = json.loads(path.read_text(encoding="utf-8"))
    if (result.get("schemaVersion") != ARCHIVE_VERSION or result.get("demoSha256") != digest
            or result.get("options") != options or result.get("parserVersion") != PARSER_VERSION):
        raise ValueError("Archive configuration mismatch: " + str(directory))
    for name, info in result["tables"].items():
        path = directory / name
        if not path.is_file() or sha256(path) != info["sha256"]:
            raise ValueError("Missing or modified archive table: " + str(path))
    return result


def archive(demo, output, *, step=8, tick_rate=64.0, extra_fields=(), resume=False):
    """Export all discovered events, sampled state, projectiles, drops and player info.

    Optional parser-query failures are recorded explicitly; core event/state failures
    abort and never create the completion marker. Tick rate is a declared assumption.
    """
    if step < 1 or not math.isfinite(tick_rate) or tick_rate <= 0:
        raise ValueError("step and tick_rate must be positive")
    if importlib.metadata.version("demoparser2") != PARSER_VERSION:
        raise ValueError("Use demoparser2==" + PARSER_VERSION)
    from demoparser2 import DemoParser
    demo = Path(demo)
    digest = sha256(demo)
    directory = Path(output) / digest
    options = dict(tickStep=step, tickRate=tick_rate, extraFields=sorted(set(extra_fields)))
    if directory.exists():
        if resume:
            return verify_archive(directory, digest, options)
        raise ValueError("Archive exists; use --resume or a new output root: " + str(directory))
    parser = DemoParser(str(demo))
    header = parser.parse_header()
    names = sorted(set(parser.list_game_events()) | {"round_start", "round_end"})
    if any(not re.fullmatch(r'[a-zA-Z0-9_]+', name) for name in names):
        raise ValueError("Unsafe parser event name")
    directory.mkdir(parents=True)
    result = dict(schemaVersion=ARCHIVE_VERSION, demoSha256=digest, demoFile=demo.name,
                  demoBytes=demo.stat().st_size, parserVersion=PARSER_VERSION,
                  header=header, options=options, tables={}, unavailable={},
                  discoveredEvents=names, updatedFields=parser.list_updated_fields(),
                  notes=["Unfiltered archive: warmup, restarts, spectators and incomplete rounds are retained.",
                         "Absolute demo ticks; seconds = tick / declared tickRate, not round-relative time.",
                         "Rows preserve within-type parser order; cross-type network order is unknown.",
                         "Trajectory coverage is first through last discovered event, including event ticks and preceding ticks.",
                         "Spotted state is network telemetry, not geometric visibility or human awareness.",
                         "No intended shot targets, reaction times, role adherence or fitted attributes inferred."])
    ticks = set()
    parsed = parser.parse_events(names, player=EVENT_CONTEXT, other=STATE_FIELDS)
    returned = set()
    for name, frame in parsed:
        returned.add(name)
        frame = frame.copy()
        frame.insert(0, "parser_row", range(len(frame)))
        if "tick" in frame:
            ticks.update(int(t) for t in frame['tick'].dropna())
        result['tables']['events/' + name + '.csv'] = write_frame(directory / 'events' / (name + '.csv'), frame)
    for name in sorted(set(names) - returned):
        result['unavailable']['event:' + name] = 'Parser returned no table'
    del parsed
    selected = sample_ticks(ticks, step)
    if not selected:
        raise ValueError("No event ticks; cannot establish trajectory coverage")
    fields = list(dict.fromkeys(PLAYER_FIELDS + STATE_FIELDS + options['extraFields']))
    frame = parser.parse_ticks(fields, ticks=selected)
    frame.insert(0, 't_demo_s', frame['tick'] / tick_rate)
    result['tables']['player_ticks.csv'] = write_frame(directory / 'player_ticks.csv', frame)
    result['trajectory'] = dict(firstRequestedTick=selected[0], lastRequestedTick=selected[-1],
                                requestedTicks=len(selected), returnedTicks=int(frame['tick'].nunique()))
    del frame
    for filename, method in [('grenades.csv', 'parse_grenades'), ('item_drops.csv', 'parse_item_drops'),
                              ('player_info.csv', 'parse_player_info')]:
        try:
            frame = getattr(parser, method)()
        except Exception as error:
            result['unavailable'][filename] = str(error)
        else:
            result['tables'][filename] = write_frame(directory / filename, frame)
    # Written last: failed extraction is never mistaken for a reusable archive.
    write_json(directory / 'archive.json', result)
    return result


def main():
    """Process files or recursively discovered demo directories, with durable per-file results."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('inputs', nargs='+', type=Path)
    parser.add_argument('--out', required=True, type=Path)
    parser.add_argument('--tick-step', type=int, default=8, help='Periodic sample interval; 1 retains every tick (large)')
    parser.add_argument('--tick-rate', type=float, default=64.0)
    parser.add_argument('--extra-field', action='append', default=[])
    parser.add_argument('--resume', action='store_true')
    args = parser.parse_args()
    if args.tick_step < 1 or not math.isfinite(args.tick_rate) or args.tick_rate <= 0:
        parser.error('tick-step and tick-rate must be positive')
    files = set()
    for path in args.inputs:
        if path.is_dir():
            files.update(p.resolve() for p in path.rglob('*') if p.is_file() and p.suffix.lower() == '.dem')
        elif path.is_file() and path.suffix.lower() == '.dem':
            files.add(path.resolve())
        else:
            parser.error('Missing demo file/directory: ' + str(path))
    if not files:
        parser.error('No .dem files found')
    failures = 0
    seen = set()
    for index, path in enumerate(sorted(files), 1):
        print('[%d/%d] %s' % (index, len(files), path.name), flush=True)
        try:
            digest = sha256(path)
            if digest in seen:
                print('  Duplicate content; already processed', flush=True)
                continue
            result = archive(path, args.out, step=args.tick_step, tick_rate=args.tick_rate,
                             extra_fields=args.extra_field, resume=args.resume)
            seen.add(digest)
            print('  %s: %d tables, %d unavailable' % (result['demoSha256'], len(result['tables']),
                                                      len(result['unavailable'])), flush=True)
        except Exception as error:
            failures += 1
            print('  FAILED: ' + str(error), flush=True)
    if failures:
        raise SystemExit('%d demo(s) failed; completed archives remain reusable with --resume' % failures)


if __name__ == '__main__':
    main()
