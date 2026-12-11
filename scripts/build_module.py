"""Build a reproducible Magisk/KernelSU manager-installable ZIP, without device data."""
from pathlib import Path
import zipfile

project = Path(__file__).resolve().parents[1]
output = project / 'module/build/screentime-enhanced-backup-v0.1.0.zip'
names = ('module.prop', 'skip_mount', 'customize.sh', 'backup.sh', 'service.sh', 'worker.sh', 'action.sh')
output.parent.mkdir(parents=True, exist_ok=True)
with zipfile.ZipFile(output, 'w', compression=zipfile.ZIP_DEFLATED) as archive:
    for name in names:
        content = (project / 'module' / name).read_bytes().replace(b'\r\n', b'\n')
        entry = zipfile.ZipInfo(name, date_time=(2026, 12, 11, 0, 0, 0))
        entry.create_system = 3
        entry.external_attr = (0o100755 if name.endswith('.sh') else 0o100644) << 16
        entry.compress_type = zipfile.ZIP_DEFLATED
        archive.writestr(entry, content)
print(output)
