"""Manifest replay must never parse unverified files or accept paths outside its root."""
import hashlib
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
from .run_manifest import run


class ManifestTest(unittest.TestCase):
    """Checksum and traversal checks occur before invoking the native parser."""

    def test_bad_hash_stops_before_parser(self):
        with tempfile.TemporaryDirectory() as temp:
            root=Path(temp); (root/"sample.dem").write_bytes(b"synthetic fixture")
            manifest=dict(manifestVersion=1,event="fixture",map="de_mirage",parser={"tool":"demoparser2","version":"0.42.0"},
                          demos=[dict(demoFile="sample.dem",sha256="0"*64,playedAt="2026-09-08",matchUrl="https://example.invalid")])
            path=root/"manifest.json";path.write_text(json.dumps(manifest))
            with patch("tools.refstats.run_manifest.extract") as extract:
                with self.assertRaisesRegex(ValueError,"hash mismatch"):
                    run(path,root,root/"output")
                extract.assert_not_called()

    def test_successful_preflight_passes_provenance(self):
        with tempfile.TemporaryDirectory() as temp:
            root=Path(temp); content=b"synthetic fixture"; (root/"sample.dem").write_bytes(content)
            sha=hashlib.sha256(content).hexdigest()
            manifest=dict(manifestVersion=1,event="fixture",map="de_mirage",parser={"tool":"demoparser2","version":"0.42.0"},
                          demos=[dict(demoFile="sample.dem",sha256=sha,playedAt="2026-09-08",matchUrl="https://example.invalid")])
            path=root/"manifest.json";path.write_text(json.dumps(manifest))
            with patch("tools.refstats.run_manifest.extract",return_value={"source":{"gameBuild":"fixture"}}) as extract:
                self.assertEqual([str(root/"output"/sha)],run(path,root,root/"output"))
                self.assertEqual("professional",extract.call_args.args[2]["sampleKind"])
                self.assertEqual("fixture",extract.call_args.args[2]["event"])
