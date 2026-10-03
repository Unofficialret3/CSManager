"""Fail closed on wrong diagnostic runtime, source or content before match creation."""
import copy
import gzip
import tempfile
from pathlib import Path
import unittest
from pipeline import validate_identity, validate_duplicate, normalized_event_hash

class PressureRuntimeTest(unittest.TestCase):
    def test_exact_declared_mode_passes(self):
        expected={'mode':'LOW','fixedImportance':0,'jars':{'engine.jar':'low'},'content':{'map':'frozen'},'source':{'core':'clamped'},'java':'same'}
        self.assertIsNone(validate_identity(expected,copy.deepcopy(expected)))
    def test_wrong_mode_value_jar_source_content_or_java_fails(self):
        expected={'mode':'LOW','fixedImportance':0,'jars':{'engine.jar':'low'},'content':{'map':'frozen'},'source':{'core':'clamped'},'java':'same'}
        for key,value in [('mode','HIGH'),('fixedImportance',43/60),('jars',{'engine.jar':'accepted'}),('content',{'map':'changed'}),('source',{'core':'changed'}),('java','other')]:
            actual=copy.deepcopy(expected);actual[key]=value
            with self.assertRaises(ValueError):validate_identity(expected,actual)

class DuplicateEvidenceTest(unittest.TestCase):
    def evidence(self):
        return dict(signature={'eventHash':'canonical'},verified={'rounds':20},metricRounds=[{'plant':0}],
                    normalizedEventSha256='same-json-data',rawSha256={'events.jsonl.gz':'envelope-a','replay.json':'same-replay','round-loadouts.json':'same-gear'})
    def test_json_object_order_may_change_but_all_semantic_evidence_must_match(self):
        first=self.evidence();second=self.evidence();second['rawSha256']['events.jsonl.gz']='envelope-b'
        self.assertIsNone(validate_duplicate(first,second))
        for key,value in [('signature',{'eventHash':'changed'}),('verified',{'rounds':19}),('metricRounds',[{'plant':1}]),('normalizedEventSha256','changed-json-data'),('rawSha256',{'events.jsonl.gz':'envelope-b','replay.json':'changed','round-loadouts.json':'same-gear'})]:
            altered=copy.deepcopy(second);altered[key]=value
            with self.assertRaises(ValueError):validate_duplicate(first,altered)

class ParsedEventIdentityTest(unittest.TestCase):
    def test_actual_gzip_exports_ignore_only_object_order_and_reject_changed_data(self):
        with tempfile.TemporaryDirectory() as directory:
            paths=[Path(directory)/f'{index}.gz' for index in range(3)]
            lines=['{"type":"Damage","data":{"hp":9,"actor":1}}\n',
                   '{"data":{"actor":1,"hp":9},"type":"Damage"}\n',
                   '{"data":{"actor":1,"hp":99},"type":"Damage"}\n']
            for path,line in zip(paths,lines):
                with gzip.open(path,'wt') as stream:stream.write(line)
            self.assertEqual(normalized_event_hash(paths[0]),normalized_event_hash(paths[1]))
            self.assertNotEqual(normalized_event_hash(paths[0]),normalized_event_hash(paths[2]))
