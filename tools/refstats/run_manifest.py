"""Reproduce local demo extraction from a versioned manifest; no automatic downloads."""
import argparse
from datetime import date
import hashlib
import json
from pathlib import Path
from .extract_demos import extract, PARSER_VERSION


def run(manifest_path, demo_root, output):
    """Validate every input/hash before extraction, then process in manifest order."""
    manifest=json.loads(Path(manifest_path).read_text(encoding="utf-8"))
    if manifest.get("manifestVersion")!=1 or manifest.get("parser")!={"tool":"demoparser2","version":PARSER_VERSION}:
        raise ValueError("Unsupported manifest/parser version")
    if not manifest.get("demos") or not manifest.get("event") or not manifest.get("map"):
        raise ValueError("Manifest needs demos, event and map")
    root=Path(demo_root).resolve(); output=Path(output)
    if output.exists(): raise ValueError("Choose a new extraction directory")
    checked=[];seen=set()
    for row in manifest["demos"]:
        path=(root/row["demoFile"]).resolve()
        if root not in path.parents or not path.is_file(): raise ValueError("Demo file missing or outside demo root")
        digest=hashlib.sha256()
        with path.open("rb") as file:
            for block in iter(lambda:file.read(1024*1024),b""): digest.update(block)
        sha=digest.hexdigest()
        if row["sha256"]!=sha or sha in seen: raise ValueError("Demo hash mismatch or duplicate demo")
        seen.add(sha);date.fromisoformat(row["playedAt"])
        url=row.get("hltvMatchUrl",row.get("matchUrl",""))
        if not url.startswith("https://"): raise ValueError("Missing match source URL")
        checked.append((path,row,url,sha))
    directories=[]
    for path,row,url,sha in checked:
        directory=output/sha
        metadata=dict(map=manifest["map"],event=manifest["event"],matchUrl=url,playedAt=row["playedAt"],
                      sampleKind="professional",tickRate=64)
        data=extract(path,directory,metadata)
        known=manifest.get("gameBuild","unknown")
        if known!="unknown" and data["source"]["gameBuild"]!=known:
            raise ValueError("Extracted demo build disagrees with manifest; extraction retained for diagnosis")
        directories.append(str(directory))
    return directories


def main():
    """Extract the manifest's local files; fail on missing data instead of silently skipping."""
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest");parser.add_argument("--demo-root",required=True);parser.add_argument("--out",required=True)
    args=parser.parse_args()
    print("\n".join(run(args.manifest,args.demo_root,args.out)))


if __name__=="__main__": main()
