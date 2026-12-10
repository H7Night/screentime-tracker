"""Independently verify an Android collector export. Never prints usage content."""
import hashlib
import json
import sys
import tarfile
import zipfile
from pathlib import PurePosixPath


def verify(path):
    with zipfile.ZipFile(path) as archive:
        names = archive.namelist()
        assert len(names) == len(set(names)), "Duplicate ZIP entry"
        assert all(not PurePosixPath(n).is_absolute() and ".." not in PurePosixPath(n).parts for n in names)
        manifest = json.loads(archive.read("manifest.json"))
        expected = {"manifest.json"}
        for item in manifest["files"]:
            name = item["path"]
            expected.add(name)
            data = archive.read(name)
            assert len(data) == item["bytes"], f"Size mismatch: {name}"
            assert hashlib.sha256(data).hexdigest() == item["sha256"], f"Hash mismatch: {name}"
        assert set(names) == expected, "Unlisted files"
        for name in ("usage-stats.json", "packages.json"):
            json.loads(archive.read(name))
        events = [json.loads(line) for line in archive.read("usage-events.jsonl").splitlines() if line]
        assert all(manifest["query_start_ms"] <= e["timestamp_ms"] < manifest["query_end_ms"] for e in events)
        if "root-usagestats.tar" in names:
            with archive.open("root-usagestats.tar") as stream:
                with tarfile.open(fileobj=stream, mode="r|*") as tar:
                    entries = sum(1 for _ in tar)
                    assert entries > 0, "Empty root archive"
        print(f"Verified: status={manifest['status']}, files={len(expected)-1}, events={len(events)}")


if __name__ == "__main__":
    verify(sys.argv[1])
