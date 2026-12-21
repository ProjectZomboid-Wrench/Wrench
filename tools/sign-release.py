"""Sign a stable loader ZIP with an Ed25519 PEM supplied by the release environment."""
import base64
import hashlib
from pathlib import Path
import re
import subprocess
import sys
import tempfile

archive = Path(sys.argv[1])
match = re.fullmatch(r"Wrench-([0-9]+\.[0-9]+\.[0-9]+)\.zip", archive.name)
if not match:
    sys.exit("Expected a stable Wrench-X.Y.Z.zip")
digest = hashlib.sha256(archive.read_bytes()).hexdigest()
body = f"wrench-v1\n{match[1]}\n{archive.stat().st_size}\n{digest}\n".encode("ascii")
with tempfile.NamedTemporaryFile() as manifest:
    manifest.write(body)
    manifest.flush()
    signature = subprocess.check_output([
        "openssl", "pkeyutl", "-sign", "-rawin", "-inkey", sys.argv[2], "-in", manifest.name
    ])
archive.with_name("wrench.release").write_bytes(body + base64.b64encode(signature) + b"\n")
