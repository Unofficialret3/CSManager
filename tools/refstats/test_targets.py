"""Provenance and immutability safeguards for actual target snapshots."""
import csv
import json
from pathlib import Path
import tempfile
import unittest
from .extract_demos import FIELDS, normalize
from .test_demo_adapter import parser_fixture
from .targets import build, collect


def export_fixture(directory, professional):
    """Write explicitly synthetic data only inside a temporary test directory."""
    tables,snapshots,source=parser_fixture()
    source.update(sampleKind="professional" if professional else "parser-test",event="SYNTHETIC UNIT TEST",
                  matchUrl="https://example.invalid/synthetic",playedAt="2026-09-01",gameBuild="test-build",
                  parser={"tool":"demoparser2","version":"0.42.0"},demoFile="synthetic.dem")
    data=normalize(tables,snapshots,source)
    directory.mkdir()
    (directory/"source.json").write_text(json.dumps(data["source"]),encoding="utf-8")
    for table,header in FIELDS.items():
        with (directory/(table+".csv")).open("w",newline="",encoding="utf-8") as file:
            writer=csv.DictWriter(file,fieldnames=header.split(","));writer.writeheader();writer.writerows(data[table])


class TargetTest(unittest.TestCase):
    """Reject fixture contamination, duplicate input and overwrites; keep unresolved fits gated."""

    def test_parser_test_cannot_be_reference(self):
        with tempfile.TemporaryDirectory() as tmp:
            path=Path(tmp)/"events";export_fixture(path,False)
            with self.assertRaisesRegex(ValueError,"Only professional"):
                collect([path])

    def test_observations_preserve_counts_and_gating(self):
        with tempfile.TemporaryDirectory() as tmp:
            path=Path(tmp)/"events";export_fixture(path,True)
            out=Path(tmp)/"reference"
            result=build([path],out,1,"2026-09-08")
            row=result["targets"][0]
            self.assertEqual(1,row["n"])
            self.assertEqual("Q",row["gateBlock"])
            self.assertEqual([],row["fitsConstants"])
            self.assertEqual(1,row["shape"]["buckets"][0]["value"])
            self.assertFalse(json.loads((out/"coverage.json").read_text())["complete"])
            with self.assertRaisesRegex(ValueError,"immutable"):
                build([path],out,1,"2026-09-08")
            with self.assertRaisesRegex(ValueError,"duplicate"):
                collect([path,path])
