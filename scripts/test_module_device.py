"""Opt-in real-device acceptance for the enhanced-backup shell module. Keeps evidence."""
import hashlib
import io
import json
import shlex
import subprocess
import tarfile
import unittest
import uuid
from pathlib import Path

PROJECT = Path(__file__).resolve().parents[1]
REMOTE = '/data/local/tmp/screentime-enhanced-backup-test.sh'

def shell(*args):
    return subprocess.run(['adb', 'shell', 'su', '-c', shlex.join(args)], capture_output=True, text=True)

class ModuleDeviceTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        source = PROJECT / 'module/backup.sh'
        pushed = subprocess.run(['adb', 'push', str(source), REMOTE], capture_output=True, text=True)
        if pushed.returncode:
            raise AssertionError('Backup implementation cannot be deployed: ' + pushed.stderr)
        cls.destination = '/data/media/0/Documents/ScreenTime/EnhancedBackup/acceptance-' + uuid.uuid4().hex

    def backup(self, **limits):
        env = ['env'] + [f'{key}={value}' for key, value in limits.items()]
        return shell(*env, '/system/bin/sh', REMOTE, '--once', self.destination)

    def manifests(self):
        result = shell('find', self.destination, '-name', 'manifest.json')
        if result.returncode:
            return []
        return sorted(result.stdout.splitlines())

    def test_01_snapshot_has_verified_payloads_in_user_storage(self):
        result = self.backup()
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        manifests = self.manifests()
        self.assertEqual(len(manifests), 1)
        metadata = json.loads(shell('cat', manifests[0]).stdout)
        self.assertEqual(metadata['status'], 'complete')
        self.assertEqual(metadata['kind'], 'enhanced_backup')
        self.assertEqual({f['path'] for f in metadata['files']}, {'root-usagestats.tar', 'dumpsys-usagestats.txt'})
        for item in metadata['files']:
            path = str(Path(manifests[0]).parent).replace('\\', '/') + '/' + item['path']
            payload = subprocess.check_output(['adb', 'exec-out', 'su', '-c', shlex.join(['cat', path])])
            self.assertEqual(len(payload), item['bytes'])
            self.assertEqual(hashlib.sha256(payload).hexdigest(), item['sha256'])
            if item['path'].endswith('.tar'):
                with tarfile.open(fileobj=io.BytesIO(payload)) as archive:
                    self.assertTrue(any(member.isfile() for member in archive))

    def test_02_low_space_pauses_without_deleting_snapshots(self):
        before = self.manifests()
        result = self.backup(SCREENTIME_MIN_FREE_KB=999999999)
        self.assertEqual(result.returncode, 2, result.stdout + result.stderr)
        self.assertEqual(self.manifests(), before)

    def test_03_budget_pauses_without_deleting_snapshots(self):
        before = self.manifests()
        result = self.backup(SCREENTIME_MAX_BACKUP_KB=1)
        self.assertEqual(result.returncode, 2, result.stdout + result.stderr)
        self.assertEqual(self.manifests(), before)

    def test_04_repeated_snapshot_preserves_original_and_deduplicates(self):
        original_path = self.manifests()[0]
        original = shell('cat', original_path).stdout
        result = self.backup()
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        self.assertEqual(len(self.manifests()), 2)
        self.assertEqual(shell('cat', original_path).stdout, original)
        for path in self.manifests():
            metadata = json.loads(shell('cat', path).stdout)
            for item in metadata['files']:
                payload = path.removesuffix('manifest.json') + item['path']
                blob = self.destination + '/.objects/' + item['sha256']
                self.assertEqual(shell('stat', '-c', '%i', payload).stdout, shell('stat', '-c', '%i', blob).stdout)

    def test_05_rejects_output_on_root_partition(self):
        result = shell('/system/bin/sh', REMOTE, '--once', '/system/screentime-test')
        self.assertNotEqual(result.returncode, 0)
        self.assertIn('destination', result.stdout + result.stderr)

    def test_06_rejects_symlink_destination(self):
        escape = self.destination + '/escape'
        self.assertEqual(shell('ln', '-s', '/system', escape).returncode, 0)
        result = shell('/system/bin/sh', REMOTE, '--once', escape)
        self.assertNotEqual(result.returncode, 0)
        self.assertIn('Symlink', result.stdout + result.stderr)
        self.assertEqual(shell('rm', escape).returncode, 0)

    def test_07_shared_storage_paths_are_visible(self):
        visible = self.destination.replace('/data/media/0/', '/sdcard/')
        result = subprocess.run(['adb', 'shell', 'ls', visible], capture_output=True, text=True)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn('latest-status.json', result.stdout)

    def test_08_rejects_symlink_object_store(self):
        destination = self.destination + '/object-link-test'
        self.assertEqual(shell('mkdir', destination).returncode, 0)
        self.assertEqual(shell('ln', '-s', '/system', destination + '/.objects').returncode, 0)
        result = shell('/system/bin/sh', REMOTE, '--once', destination)
        self.assertNotEqual(result.returncode, 0)
        self.assertIn('Symlink', result.stdout + result.stderr)
        self.assertEqual(shell('rm', destination + '/.objects').returncode, 0)

if __name__ == '__main__':
    unittest.main(verbosity=2)
