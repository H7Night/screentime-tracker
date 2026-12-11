"""Verify a downloaded enhanced-backup directory without printing usage content."""
import hashlib
import json
import sys
import tarfile
from pathlib import Path

def verify(directory):
    root = Path(directory).resolve()
    manifest = json.loads((root / 'manifest.json').read_text(encoding='utf-8'))
    assert manifest['schema_version'] == 1 and manifest['kind'] == 'enhanced_backup'
    expected = {'manifest.json'}
    assert manifest['files'], 'No backup payloads'
    for item in manifest['files']:
        name = item['path']
        assert name in {'root-usagestats.tar', 'dumpsys-usagestats.txt', 'backup-errors.txt'} and name not in expected
        expected.add(name)
        file = root / name
        assert file.is_file() and not file.is_symlink()
        assert file.stat().st_size == item['bytes'], 'Size mismatch'
        assert hashlib.sha256(file.read_bytes()).hexdigest() == item['sha256'], 'Hash mismatch'
    assert {file.name for file in root.iterdir()} == expected, 'Unlisted backup file'
    if manifest['status'] == 'complete':
        assert not manifest['source_errors']
        assert {'root-usagestats.tar', 'dumpsys-usagestats.txt'} <= expected
        with tarfile.open(root / 'root-usagestats.tar') as archive:
            assert any(member.isfile() for member in archive), 'No raw history files'
    print(f"Verified enhanced backup: status={manifest['status']}, files={len(expected)-1}")

if __name__ == '__main__':
    verify(sys.argv[1])
