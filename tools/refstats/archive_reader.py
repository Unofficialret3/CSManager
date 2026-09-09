"""Read archived CSV facts into the existing D6 contract without a demo parser."""
import csv
import json
from pathlib import Path
from .archive_demos import verify_archive
from .extract_demos import normalize, write_export


def decode(value, dtype, name):
    """Restore typed parser scalars; exact Steam IDs always remain strings."""
    if value == '':
        return None
    if 'steamid' in name:
        return value
    if dtype.lower().startswith(('int', 'uint')):
        return int(value)
    if dtype.lower().startswith('float'):
        return float(value)
    if dtype.lower() == 'bool':
        return value == 'True'
    return value


def read_rows(directory, name, metadata, ticks=None):
    """Stream CSV, selecting freeze ticks before allocating decoded records."""
    types = metadata['tables'][name]['types']
    with (directory / name).open(encoding='utf-8', newline='') as stream:
        for row in csv.DictReader(stream):
            if ticks is not None and int(row['tick']) not in ticks:
                continue
            yield {key: decode(value, types[key], key) for key, value in row.items()}


def extract_archive(directory, output, source):
    """Validate provenance and archive integrity before emitting neutral round facts."""
    directory, output = Path(directory), Path(output)
    if output.exists():
        raise ValueError('Output directory already exists; choose a new directory')
    info = json.loads((directory / 'archive.json').read_text(encoding='utf-8'))
    verify_archive(directory, info['demoSha256'], info['options'])
    if info['header'].get('map_name') != source['map']:
        raise ValueError('Archive map does not match declared dataset')
    if info['options']['tickRate'] != source['tickRate']:
        raise ValueError('Archive tick rate does not match declared dataset')
    tables = {Path(name).stem: list(read_rows(directory, name, info))
              for name in info['tables'] if name.startswith('events/')}
    ticks = {row['tick'] for row in tables.get('round_freeze_end', [])}
    snapshots = list(read_rows(directory, 'player_ticks.csv', info, ticks))
    source = dict(source, schemaVersion=1, source='demo', demoSha256=info['demoSha256'],
                  demoFile=info['demoFile'], parser={'tool': 'demoparser2', 'version': info['parserVersion']},
                  header=info['header'], gameBuild=info['header'].get('patch_version', 'unknown'),
                  archiveSchemaVersion=info['schemaVersion'])
    return write_export(normalize(tables, snapshots, source), tables, output)
