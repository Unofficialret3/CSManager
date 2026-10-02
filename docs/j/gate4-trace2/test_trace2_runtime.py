"""Reject undeclared input/source/executable changes before diagnostic interpretation."""
import hashlib
import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
import zipfile

SPEC=importlib.util.spec_from_file_location('trace2_report',Path(__file__).with_name('report-trace2.py'))
REPORT=importlib.util.module_from_spec(SPEC);SPEC.loader.exec_module(REPORT)


class RuntimeGuardTest(unittest.TestCase):
    def fixture(self,root):
        a,b=root/'baseline',root/'ablation'
        for folder,content in ((a,b'before'),(b,b'after')):
            (folder/'lib').mkdir(parents=True)
            with zipfile.ZipFile(folder/'lib/engine.jar','w') as z:
                z.writestr(REPORT.CLASS,content);z.writestr('Other.class',b'same')
            metadata=dict(protocol=dict(series=1,firstSeed=20,bestOf=1,forceMap='Map1',pool='pool'),
                          java='same',contentSha256={'map':'same'},
                          sourceSha256={REPORT.CORE:content.decode(),'other':'same'},
                          jars={'engine.jar':REPORT.sha(folder/'lib/engine.jar')})
            (folder/'manifest.json').write_text(json.dumps(metadata))
        mechanism=dict(coreSourceSha256=dict(baseline='before',ablation='after'),
                       runtimeDelta={'engine.jar':dict(baselineJarSha256=REPORT.sha(a/'lib/engine.jar'),
                            candidateJarSha256=REPORT.sha(b/'lib/engine.jar'),changedClassOrJsonEntries=[REPORT.CLASS])})
        arm=dict(count=1,firstSeed=20,forceMap='Map1')
        return a,b,arm,mechanism

    def test_exact_single_seam_passes(self):
        with tempfile.TemporaryDirectory() as directory:
            a,b,arm,mechanism=self.fixture(Path(directory))
            REPORT.validate_inputs(a,b,arm,'pool',mechanism)

    def test_reject_protocol_source_and_content_drift(self):
        for key,value in (('java','different'),('contentSha256',{}),('sourceSha256',{}),('protocol',{})):
            with tempfile.TemporaryDirectory() as directory:
                a,b,arm,mechanism=self.fixture(Path(directory))
                metadata=json.loads((b/'manifest.json').read_text());metadata[key]=value
                (b/'manifest.json').write_text(json.dumps(metadata))
                with self.assertRaises(ValueError):REPORT.validate_inputs(a,b,arm,'pool',mechanism)

    def test_reject_changed_jar_bytes_even_if_class_scope_would_match(self):
        with tempfile.TemporaryDirectory() as directory:
            a,b,arm,mechanism=self.fixture(Path(directory))
            with zipfile.ZipFile(b/'lib/engine.jar','a') as z:z.writestr('new.class',b'extra')
            with self.assertRaises(ValueError):REPORT.validate_inputs(a,b,arm,'pool',mechanism)

    def test_reject_a_second_class_change_even_with_matching_hashes_and_declared_delta(self):
        with tempfile.TemporaryDirectory() as directory:
            a,b,arm,mechanism=self.fixture(Path(directory))
            with zipfile.ZipFile(b/'lib/engine.jar','w') as z:
                z.writestr(REPORT.CLASS,b'after');z.writestr('Other.class',b'changed')
            digest=REPORT.sha(b/'lib/engine.jar')
            metadata=json.loads((b/'manifest.json').read_text());metadata['jars']['engine.jar']=digest
            (b/'manifest.json').write_text(json.dumps(metadata))
            mechanism['runtimeDelta']['engine.jar'].update(candidateJarSha256=digest,
                    changedClassOrJsonEntries=['Other.class',REPORT.CLASS])
            with self.assertRaises(ValueError):REPORT.validate_inputs(a,b,arm,'pool',mechanism)


if __name__=='__main__':unittest.main()
