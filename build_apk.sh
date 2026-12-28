#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="/opt/android-sdk"
BT="$SDK/build-tools/35.0.0"
PLATFORM="$SDK/platforms/android-35/android.jar"

BUILD="$ROOT/build"
KEYDIR="/home/antigravity/.phonedive-keys"
KEYSTORE="$KEYDIR/phonedive-release.keystore"
KEY_ALIAS="phonedive"
KEY_PASS="phonedive1234"

OUT_DIR="$ROOT/release"
FINAL_APK="$OUT_DIR/PhoneDive-Masr-v1.0.2-Release.apk"

echo "==============================================="
echo " Building PhoneDive Masr v1.0.2 Release APK "
echo "==============================================="

rm -rf "$BUILD" "$OUT_DIR"
mkdir -p "$BUILD/gen" "$BUILD/obj" "$BUILD/test_obj" "$BUILD/dex" "$OUT_DIR" "$KEYDIR"

# 1. Compile resources
echo "1) Compiling resources with aapt2..."
"$BT/aapt2" compile --dir "$ROOT/res" -o "$BUILD/res.zip"

echo "2) Linking APK with aapt2..."
"$BT/aapt2" link \
  -o "$BUILD/unaligned.apk" \
  -I "$PLATFORM" \
  --manifest "$ROOT/AndroidManifest.xml" \
  -A "$ROOT/assets" \
  --java "$BUILD/gen" \
  --auto-add-overlay \
  "$BUILD/res.zip"

# 2. Compile Java sources
echo "3) Compiling Java sources with javac against Android 35..."
javac -source 11 -target 11 \
  -cp "$PLATFORM" \
  -d "$BUILD/obj" \
  $(find "$ROOT/src" "$BUILD/gen" -name "*.java")

# 3. Compile and Run Unit Tests
echo "4) Running Unit Test Suite..."
javac -source 11 -target 11 \
  -cp "$PLATFORM:$BUILD/obj" \
  -d "$BUILD/test_obj" \
  "$ROOT/tests/PhoneDiveTests.java"

java -cp "$PLATFORM:$BUILD/obj:$BUILD/test_obj" tests.PhoneDiveTests

# 4. Convert classes to DEX with d8
echo "5) Converting bytecode to DEX with d8..."
"$BT/d8" --release --min-api 26 --lib "$PLATFORM" \
  --output "$BUILD/dex" \
  $(find "$BUILD/obj" -name "*.class")

# 5. Add classes.dex into APK
echo "6) Adding classes.dex to package..."
cp "$BUILD/dex/classes.dex" "$BUILD/classes.dex"
(cd "$BUILD" && zip -q -u unaligned.apk classes.dex)

# 6. Zipalign APK
echo "7) Zip-aligning APK (4-byte boundary)..."
"$BT/zipalign" -f -p 4 "$BUILD/unaligned.apk" "$BUILD/aligned.apk"

# 7. Create Keystore if needed
if [ ! -f "$KEYSTORE" ]; then
    echo "8) Generating release signing keystore..."
    keytool -genkeypair -v \
      -keystore "$KEYSTORE" \
      -alias "$KEY_ALIAS" \
      -keyalg RSA \
      -keysize 2048 \
      -validity 10000 \
      -storepass "$KEY_PASS" \
      -keypass "$KEY_PASS" \
      -dname "CN=PhoneDive Masr, OU=Kemet AI Labs, O=Kemet, L=Cairo, ST=Cairo, C=EG"
fi

# 8. Sign APK with apksigner (v2 + v3 scheme)
echo "9) Signing release APK with apksigner..."
"$BT/apksigner" sign \
  --ks "$KEYSTORE" \
  --ks-pass "pass:$KEY_PASS" \
  --ks-key-alias "$KEY_ALIAS" \
  --key-pass "pass:$KEY_PASS" \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --out "$FINAL_APK" \
  "$BUILD/aligned.apk"

# 9. Verify Signature
echo "10) Verifying signature..."
"$BT/apksigner" verify --verbose "$FINAL_APK"

echo "==============================================="
echo " Build Succeeded! "
echo " Deliverable: $FINAL_APK"
ls -lh "$FINAL_APK"
echo "==============================================="
