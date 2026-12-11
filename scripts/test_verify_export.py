import hashlib
import json
import tempfile
import unittest
import zipfile
from pathlib import Path
from verify_export import verify

class VerifyExportTest(unittest.TestCase):
    def export(self, directory, source_errors):
        payloads = {'usage-stats.json': b'[]', 'packages.json': b'{}', 'usage-events.jsonl': b'',
                    'root-usagestats.tar': b'incomplete tar evidence'}
        metadata = {'status': 'complete', 'collection_status': 'complete',
                    'capture_profile': 'standard_with_optional_backup', 'enhanced_backup_status': 'incomplete',
                    'query_start_ms': 0, 'query_end_ms': 100, 'source_errors': source_errors,
                    'files': [{'path': name, 'bytes': len(data), 'sha256': hashlib.sha256(data).hexdigest()} for name, data in payloads.items()]}
        path = Path(directory) / 'export.zip'
        with zipfile.ZipFile(path, 'w') as archive:
            for name, data in payloads.items():
                archive.writestr(name, data)
            archive.writestr('manifest.json', json.dumps(metadata))
        return path

    def test_failed_optional_snapshot_is_verified_as_evidence_not_a_successful_tar(self):
        with tempfile.TemporaryDirectory() as directory:
            verify(self.export(directory, {'root-usagestats.tar': 'timeout'}))

    def test_complete_standard_capture_cannot_hide_usage_source_error(self):
        with tempfile.TemporaryDirectory() as directory:
            with self.assertRaises(AssertionError):
                verify(self.export(directory, {'root-usagestats.tar': 'timeout', 'usage-events.jsonl': 'denied'}))

if __name__ == '__main__':
    unittest.main()
