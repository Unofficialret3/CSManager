"""Completion requires a released owner and the exact declaration inventory."""
import tempfile
import unittest
from pathlib import Path
from finish_campaign import ready, needs_wait
from unittest.mock import patch

class FinishTest(unittest.TestCase):
    def test_partial_or_owned_capture_never_ready(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory);(root/'a').mkdir();arms=[dict(name='a',count=1)]
            self.assertFalse(ready(root,arms));(root/'a/verified-0001.json').write_text('{}')
            (root/'owner.lock').write_text('123');self.assertFalse(ready(root,arms))
            (root/'owner.lock').unlink();self.assertTrue(ready(root,arms))
            (root/'a/verified-0002.json').write_text('{}');self.assertFalse(ready(root,arms))

class FinishRaceTest(unittest.TestCase):
    def test_owner_release_during_read_rechecks_complete_inventory(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory);(root/'a').mkdir();(root/'a/verified-0001.json').write_text('{}')
            owner=root/'owner.lock';owner.write_text('123')
            def released(path,*args,**kwargs):
                owner.unlink();raise FileNotFoundError('Capture completed and released ownership')
            with patch.object(Path,'read_text',released):
                self.assertFalse(needs_wait(root,[dict(name='a',count=1)]))
