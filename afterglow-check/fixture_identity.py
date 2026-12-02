"""Identify the approved game's contents independently of ZIP compression metadata."""
from hashlib import sha256
from pathlib import Path
import sys
from zipfile import ZipFile

def content_digest(path):
    with ZipFile(path) as archive:
        entries=sorted(member.filename for member in archive.infolist() if not member.is_dir())
        if len(entries)!=len(set(entries)):
            raise ValueError("Duplicate game entry")
        result=sha256()
        for name in entries:
            result.update(name.encode("utf-8")+b"\0"+sha256(archive.read(name)).digest())
        return result.hexdigest()

if __name__=="__main__":
    jar=Path(sys.argv[1])
    observed=content_digest(jar)
    if observed!="1daf53643ec952699986d6707c8ab09933bb36b06cc02e6da414d5765cefcb3d":
        raise SystemExit("Game fixture content mismatch: "+observed)
    print(sha256(jar.read_bytes()).hexdigest())
