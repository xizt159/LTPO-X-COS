#!/usr/bin/env bash
# Build an installable APK from source.
# Requirements: JDK 17+ and Android SDK (build-tools 34+, platform android-34+).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MOD="$ROOT/module"
VERSION_FILE="$ROOT/version.properties"

VER_NAME="$(grep '^versionName=' "$VERSION_FILE" | cut -d= -f2)"
VER_CODE="$(grep '^versionCode=' "$VERSION_FILE" | cut -d= -f2)"
echo "LTPO-X (COS) v$VER_NAME ($VER_CODE)"

SDK="${ANDROID_SDK:-${ANDROID_HOME:-$HOME/Library/Android/sdk}}"
BT="${BUILD_TOOLS:-$(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -V | tail -1)}"
PLATFORM="${ANDROID_JAR:-$(ls -d "$SDK"/platforms/android-* 2>/dev/null | sort -V | tail -1)/android.jar}"
LIBXPOSED="$ROOT/libs/libxposed-api-102.jar"

JAVAC="${JAVAC:-javac}"
D8="$BT/d8"
AAPT2="$BT/aapt2"
ZIPALIGN="$BT/zipalign"
APKSIGNER="$BT/apksigner"

KEYSTORE="${KEYSTORE:-$ROOT/keystore.jks}"
KS_PASS="${KS_PASS:-modpass}"
KS_KEY_PASS="${KS_KEY_PASS:-$KS_PASS}"
KS_ALIAS="${KS_ALIAS:-modkey}"
OUT="${OUT:-$ROOT/out}"
APK_NAME="${APK_NAME:-LTPO-X-COS-v$VER_NAME.apk}"

for f in "$D8" "$AAPT2" "$ZIPALIGN" "$APKSIGNER" "$PLATFORM" "$LIBXPOSED"; do
  [ -e "$f" ] || { echo "Missing dependency: $f" >&2; exit 1; }
done

echo "[1/6] Cleaning output"
rm -rf "$OUT"; mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/apk"

echo "[2/6] Compiling Java"
find "$MOD/src" -name '*.java' > "$OUT/sources.txt"
python3 "$ROOT/scripts/generate_build_info.py" "$OUT/generated" >> "$OUT/sources.txt"
"$JAVAC" --release 11 -encoding UTF-8 \
  -cp "$PLATFORM:$LIBXPOSED" \
  -d "$OUT/classes" @"$OUT/sources.txt"

echo "[3/6] Generating DEX with d8"
find "$OUT/classes/com" -name '*.class' > "$OUT/classes.txt"
"$D8" --release --min-api 29 --lib "$PLATFORM" --output "$OUT/dex" @"$OUT/classes.txt"

echo "[4/6] Compiling and linking resources"
"$AAPT2" compile --dir "$MOD/res" -o "$OUT/res.zip"
sed -E "s/android:versionCode=\"[0-9]+\"/android:versionCode=\"$VER_CODE\"/; s/android:versionName=\"[^\"]*\"/android:versionName=\"$VER_NAME\"/" \
  "$MOD/AndroidManifest.xml" > "$OUT/AndroidManifest.xml"
"$AAPT2" link -o "$OUT/apk/base.apk" -I "$PLATFORM" \
  --manifest "$OUT/AndroidManifest.xml" "$OUT/res.zip"

echo "[5/6] Packaging (including assets and root META-INF/xposed)"
python3 - "$MOD" "$OUT" <<'PY'
from pathlib import Path
import sys, zipfile
mod, out = map(Path, sys.argv[1:])
with zipfile.ZipFile(out/"apk"/"base.apk") as src, \
     zipfile.ZipFile(out/"apk"/"unsigned.apk", "w", zipfile.ZIP_DEFLATED) as dst:
    for name in src.namelist():
        compression = zipfile.ZIP_STORED if name == "resources.arsc" else zipfile.ZIP_DEFLATED
        dst.writestr(name, src.read(name), compress_type=compression)
    dst.write(out/"dex"/"classes.dex", "classes.dex")
    assets = mod/"assets"
    for f in assets.rglob("*"):
        if not f.is_file():
            continue
        rel = f.relative_to(assets).as_posix()
        dst.write(f, "assets/" + rel)
        # Modern Xposed API entry points, scopes, and module.prop must be at the APK root under META-INF/xposed/.
        if rel.startswith("META-INF/"):
            dst.write(f, rel)
PY

echo "[6/6] Aligning and signing"
"$ZIPALIGN" -f -p 4 "$OUT/apk/unsigned.apk" "$OUT/apk/aligned.apk"
if [ ! -f "$KEYSTORE" ]; then
  echo "Keystore not found; generating a self-signed debug key: $KEYSTORE"
  keytool -genkeypair -keystore "$KEYSTORE" -alias "$KS_ALIAS" \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$KS_PASS" -keypass "$KS_KEY_PASS" \
    -dname "CN=LTPO-X (COS), OU=Release, O=LTPO-X-COS, L=NA, S=NA, C=US"
fi
"$APKSIGNER" sign --ks "$KEYSTORE" --ks-key-alias "$KS_ALIAS" \
  --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_KEY_PASS" \
  --out "$OUT/$APK_NAME" "$OUT/apk/aligned.apk"
"$APKSIGNER" verify --verbose "$OUT/$APK_NAME" | head -5
"$ZIPALIGN" -c -p 4 "$OUT/$APK_NAME"
python3 "$ROOT/scripts/check_apk_resources.py" "$OUT/$APK_NAME"

echo "Build complete: $OUT/$APK_NAME"
shasum -a 256 "$OUT/$APK_NAME"
