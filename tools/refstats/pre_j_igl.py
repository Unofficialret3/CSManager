"""Freeze inputs/runtime and execute the predeclared held-out IGL matrix."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil
import subprocess


def main():
    """Keep a self-contained working directory so rebuilds cannot alter a running experiment."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out', type=Path, required=True)
    parser.add_argument('--runtime', type=Path, default=Path('batch/build/install/batch'))
    parser.add_argument('--seed-base', type=int, default=5500000)
    args = parser.parse_args()
    root = args.out.resolve()
    root.mkdir(parents=True, exist_ok=False)
    shutil.copytree(args.runtime, root/'runtime')
    shutil.copytree('data/tactics', root/'data/tactics')
    shutil.copytree('data/tactic-experiments', root/'data/tactic-experiments')
    shutil.copytree('data/maps', root/'data/maps')
    commands = []
    for map_name, count, seed in [('arena_01', 1000, args.seed_base), ('control_01', 1000, args.seed_base+100000), ('data/maps/Map1.json', 500, args.seed_base+200000)]:
        commands.append(['java', '-Xmx768m', '-Djava.util.concurrent.ForkJoinPool.common.parallelism=6',
                         '-cp', str(root/'runtime/lib/*'), 'io.github.unofficialret3.cssim.batch.IglAcceptance',
                         str(root/Path(map_name).stem), str(count), str(seed), map_name])
    manifest = dict(commands=commands, familyOffsets=dict(style=0, cost=10000, utility=20000, discipline=30000, quality=40000),
                    design='Independent rounds, paired within family. 1000 samples/arm on each control map, 500 on Map1. No re-tuning on these seeds.',
                    files={p.relative_to(root).as_posix(): hashlib.sha256(p.read_bytes()).hexdigest()
                           for p in sorted(root.rglob('*')) if p.is_file()},
                    sourceFiles={str(p): hashlib.sha256(p.read_bytes()).hexdigest()
                                 for folder in ['engine/src/main/java', 'batch/src/main/java']
                                 for p in sorted(Path(folder).rglob('*.java'))})
    (root/'manifest.json').write_text(json.dumps(manifest, indent=2)+'\n')
    for command in commands:
        print('Running', command[-1], flush=True)
        with (root/(Path(command[-1]).stem+'.log')).open('w') as log:
            subprocess.run(command, cwd=root, stdout=log, stderr=subprocess.STDOUT, check=True)
    for name, digest in manifest['files'].items():
        if hashlib.sha256((root/name).read_bytes()).hexdigest() != digest:
            raise ValueError('Input changed during measurement: '+name)
    (root/'complete.json').write_text(json.dumps(dict(verifiedFrozenInputs=True, rounds=47500), indent=2)+'\n')


if __name__ == '__main__':
    main()
