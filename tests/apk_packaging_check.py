"""Check shell APK packaging and Android resource-table requirements."""
import importlib.util
from pathlib import Path
import subprocess
import sys
import tempfile
import zipfile

root = Path(__file__).resolve().parents[1]
sys.dont_write_bytecode = True
spec = importlib.util.spec_from_file_location(
    "check_apk_resources", root / "scripts" / "check_apk_resources.py"
)
checker = importlib.util.module_from_spec(spec)
spec.loader.exec_module(checker)

if len(sys.argv) != 2:
    raise SystemExit("Usage: apk_packaging_check.py ZIPALIGN")

with tempfile.TemporaryDirectory() as temporary:
    out = Path(temporary)
    (out / "apk").mkdir()
    (out / "dex").mkdir()
    (out / "dex" / "classes.dex").write_bytes(b"dex" * 100)
    with zipfile.ZipFile(out / "apk" / "base.apk", "w") as base:
        base.writestr("resources.arsc", b"resource table")
        base.writestr("AndroidManifest.xml", b"manifest")

    script = (root / "scripts" / "build.sh").read_text(encoding="utf-8")
    packaging = script.split('python3 - "$MOD" "$OUT" <<\'PY\'\n', 1)[1].split("\nPY\n", 1)[0]
    subprocess.run(
        [sys.executable, "-c", packaging, str(root / "module"), str(out)], check=True
    )
    unsigned = out / "apk" / "unsigned.apk"
    with zipfile.ZipFile(unsigned) as apk:
        assert apk.getinfo("resources.arsc").compress_type == zipfile.ZIP_STORED
        assert apk.getinfo("classes.dex").compress_type == zipfile.ZIP_DEFLATED
        assert apk.getinfo("assets/META-INF/xposed/module.prop").compress_type == zipfile.ZIP_DEFLATED
        assert apk.read("META-INF/xposed/module.prop") == apk.read(
            "assets/META-INF/xposed/module.prop"
        )

    aligned = out / "apk" / "aligned.apk"
    subprocess.run([sys.argv[1], "-f", "-p", "4", str(unsigned), str(aligned)], check=True)
    checker.check_apk(aligned)
    subprocess.run([sys.argv[1], "-c", "-p", "4", str(aligned)], check=True)

    compressed = out / "compressed.apk"
    with zipfile.ZipFile(compressed, "w", zipfile.ZIP_DEFLATED) as apk:
        apk.writestr("resources.arsc", b"resource table")
    try:
        checker.check_apk(compressed)
    except ValueError as error:
        assert "uncompressed" in str(error)
    else:
        raise AssertionError("compressed resource table was accepted")

    unaligned = out / "unaligned.apk"
    with zipfile.ZipFile(unaligned, "w") as apk:
        apk.writestr("x", b"")
        apk.writestr("resources.arsc", b"resource table")
    try:
        checker.check_apk(unaligned)
    except ValueError as error:
        assert "aligned" in str(error)
    else:
        raise AssertionError("unaligned resource table was accepted")

print("PASS APK resource compression, alignment and Xposed assets")
