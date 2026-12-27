"""Generate immutable metadata for the actual compiled module, including non-Git builds."""
import datetime, hashlib, json, os, subprocess, sys
from pathlib import Path
root = Path(__file__).resolve().parent.parent
out = Path(sys.argv[1]) / 'com/ltpoxcos/GeneratedBuildInfo.java'
values = dict(line.split('=', 1) for line in (root/'version.properties').read_text().splitlines() if '=' in line)
try:
    commit = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=root, stderr=subprocess.DEVNULL, text=True).strip()
except (OSError, subprocess.CalledProcessError):
    commit = 'unavailable'
h = hashlib.sha256()
for p in sorted((root/'module').rglob('*')):
    if p.is_file():
        h.update(p.relative_to(root).as_posix().encode()+b'\0'+p.read_bytes()+b'\0')
stamp = datetime.datetime.now(datetime.timezone.utc).isoformat(timespec='seconds')
info = f"version={values['versionName']},versionCode={values['versionCode']},buildCommit={commit},buildTime={stamp},sourceHash={h.hexdigest()}"
out.parent.mkdir(parents=True, exist_ok=True)
out.write_text('package com.ltpoxcos; public final class GeneratedBuildInfo { public static final String VALUE = '+json.dumps(info)+'; }\n', encoding='utf-8')
print(out)
