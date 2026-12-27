#!/usr/bin/env bash
# Builds Voltly without Gradle or Android Studio. Needs: JDK 17+, aapt2, d8, apksigner, zip.
set -euo pipefail
cd "$(dirname "$0")"
ROOT="$(pwd)"
ANDROID_JAR="${ANDROID_JAR:-$ROOT/tools/android-36.jar}"
VERSION_CODE=15
VERSION_NAME=1.0.4
KS="$ROOT/keystore/voltly.jks"
KS_PASS=voltly123
KS_ALIAS=voltly

if [ ! -f "$ANDROID_JAR" ]; then
  echo "Missing $ANDROID_JAR (Android 16 / API 36 platform android.jar)" >&2
  exit 1
fi
for tool in aapt2 javac java d8 apksigner zip keytool; do
  command -v "$tool" >/dev/null || { echo "Missing build tool: $tool" >&2; exit 1; }
done

rm -rf build
mkdir -p build/gen build/classes build/dex dist

echo "==> Compiling resources"
aapt2 compile --dir app/src/main/res -o build/res.zip

echo "==> Linking resources"
aapt2 link -o build/base.apk \
  -I "$ANDROID_JAR" \
  --manifest app/src/main/AndroidManifest.xml \
  --java build/gen \
  --min-sdk-version 26 --target-sdk-version 36 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  --auto-add-overlay build/res.zip

echo "==> Compiling Java"
find app/src/main/java build/gen -name '*.java' > build/sources.txt
javac -encoding UTF-8 --release 8 -Xlint:-options \
  -classpath "$ANDROID_JAR:build/gen" \
  -d build/classes @build/sources.txt

echo "==> Dexing with d8"
find build/classes -name '*.class' > build/classes.txt
d8 --min-api 26 --lib "$ANDROID_JAR" --output build/dex @build/classes.txt

echo "==> Packaging"
cp build/base.apk build/unaligned.apk
(cd build/dex && zip -q -j ../unaligned.apk classes.dex)

if [ ! -f "$KS" ]; then
  mkdir -p "$(dirname "$KS")"
  echo "==> Creating demo signing key"
  keytool -genkeypair -noprompt -keystore "$KS" -storepass "$KS_PASS" -keypass "$KS_PASS" \
    -alias "$KS_ALIAS" -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Voltly, OU=Mobile, O=AntiGem, L=Local, S=Local, C=US" >/dev/null 2>&1
fi

echo "==> Signing"
# Include a v1 JAR signature as well as v2/v3: modern Android only needs v2+, but some OEM
# package installers and file managers still probe the JAR signature for compatibility.
apksigner sign --ks "$KS" --ks-key-alias "$KS_ALIAS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out dist/Voltly.apk build/unaligned.apk

echo "==> Verifying"
apksigner verify --verbose dist/Voltly.apk | sed -n '1,8p'
ls -lh dist/Voltly.apk
echo "Build complete: dist/Voltly.apk"