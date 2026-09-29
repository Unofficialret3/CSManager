"""Pre-outcome control manifest and completeness checks."""
import json
from pathlib import Path
import tempfile
import unittest

from .gate4_control import validate_manifest, required_series, same_frozen_inputs


class Gate4ControlTest(unittest.TestCase):
    def manifest(self):
        return {"schemaVersion": 1, "pool": "data/match-pools/active-v1.json",
                "arms": [
                    {"name": "map1", "bestOf": 1, "forceMap": "Map1", "firstSeed": 1000, "count": 2},
                    {"name": "bo3", "bestOf": 3, "forceMap": "", "firstSeed": 2000, "count": 2}]}

    def test_rejects_overlap_duplicate_name_and_invalid_map(self):
        manifest = self.manifest()
        validate_manifest(manifest)
        manifest["arms"][1]["firstSeed"] = 1001
        with self.assertRaisesRegex(ValueError, "Overlapping"):
            validate_manifest(manifest)
        manifest["arms"][1]["firstSeed"] = 2000
        manifest["arms"][1]["name"] = "map1"
        with self.assertRaisesRegex(ValueError, "Duplicate"):
            validate_manifest(manifest)
        manifest["arms"][1]["name"] = "bo3"
        manifest["arms"][0]["forceMap"] = "Mirage"
        with self.assertRaisesRegex(ValueError, "Invalid forced map"):
            validate_manifest(manifest)

    def test_missing_series_fails_closed(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            arm = root / "map1" / "cohort"
            (arm / "series-0001").mkdir(parents=True)
            (arm / "series-0001" / "events.jsonl.gz").write_bytes(b"fixture")
            with self.assertRaisesRegex(FileNotFoundError, "series-0002"):
                required_series(root, self.manifest())

    def test_cross_arm_content_mismatch_fails(self):
        first = {"jars": {"engine.jar": "a"}, "contentSha256": {"data/map.json": "b"},
                 "sourceSha256": {"engine/Engine.java": "c"}}
        second = json.loads(json.dumps(first))
        same_frozen_inputs([first, second])
        second["contentSha256"]["data/map.json"] = "changed"
        with self.assertRaisesRegex(ValueError, "different frozen"):
            same_frozen_inputs([first, second])


if __name__ == "__main__":
    unittest.main()
