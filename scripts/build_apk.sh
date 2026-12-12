#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DEPS="$ROOT/.termux-deps"
BUILD="$ROOT/build-termux"
ANDROID_JAR="$DEPS/android-34.jar"
GDX_JAR="$DEPS/gdx-1.12.1.jar"
GDX_JNIGEN_JAR="$DEPS/gdx-jnigen-loader-2.3.1.jar"
GDX_ANDROID_JAR="$DEPS/gdx-backend-android-1.12.1.jar"

if [ ! -f "$GDX_JNIGEN_JAR" ]; then
  curl -fL -o "$GDX_JNIGEN_JAR" https://repo1.maven.org/maven2/com/badlogicgames/gdx/gdx-jnigen-loader/2.3.1/gdx-jnigen-loader-2.3.1.jar
fi

rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/res-compiled" "$BUILD/dex" "$BUILD/lib/arm64-v8a" "$BUILD/lib/armeabi-v7a" "$BUILD/server-classes" "$ROOT/out"

echo "[1/7] Generating launcher icon & extracting libGDX native .so libraries..."
python3 "$ROOT/scripts/package_aligned_apk.py" icon "$ROOT/android/res/drawable/ic_launcher.png"
mkdir -p "$ROOT/android/assets/fonts"
unzip -o -j "$GDX_JAR" com/badlogic/gdx/utils/lsans-15.fnt com/badlogic/gdx/utils/lsans-15.png -d "$ROOT/android/assets/fonts" >/dev/null
if [ ! -f "$ROOT/android/assets/models/races/race_0.f3d" ]; then
  echo "Generating 3D .f3d models, 1440p backdrops/portraits, 2048p PBR maps & FreeType fonts..."
  clang -O3 -I/data/data/ai.antigem/files/usr/include/freetype2 "$ROOT/scripts/generate_3d_1440p_assets.c" -lfreetype -lz -lm -lpthread -o "$BUILD/gen_3d_assets"
  "$BUILD/gen_3d_assets" "$ROOT/android/assets"
fi
unzip -o -j "$DEPS/gdx-natives-arm64.jar" "*.so" -d "$BUILD/lib/arm64-v8a" >/dev/null
unzip -o -j "$DEPS/gdx-natives-armv7.jar" "*.so" -d "$BUILD/lib/armeabi-v7a" >/dev/null
mkdir -p "$ROOT/android/libs/arm64-v8a" "$ROOT/android/libs/armeabi-v7a"
cp "$BUILD/lib/arm64-v8a/"*.so "$ROOT/android/libs/arm64-v8a/"
cp "$BUILD/lib/armeabi-v7a/"*.so "$ROOT/android/libs/armeabi-v7a/"

echo "[2/7] Compiling Android resources with aapt2..."
aapt2 compile --dir "$ROOT/android/res" -o "$BUILD/res-compiled/res.zip"
aapt2 link \
  -I "$ANDROID_JAR" \
  --manifest "$ROOT/android/AndroidManifest.xml" \
  --java "$BUILD/gen" \
  -o "$BUILD/resources.ap_" \
  "$BUILD/res-compiled/res.zip"

echo "[3/7] Compiling shared + core + android Java sources..."
find "$ROOT/shared/src/main/java" "$ROOT/core/src/main/java" "$ROOT/android/src/main/java" "$BUILD/gen" -name "*.java" > "$BUILD/sources.txt"
javac -source 1.8 -target 1.8 -Xlint:-options \
  -cp "$ANDROID_JAR:$GDX_JAR:$GDX_JNIGEN_JAR:$GDX_ANDROID_JAR" \
  -d "$BUILD/classes" \
  @"$BUILD/sources.txt"

echo "[4/7] Compiling standalone Dedicated Multiplayer Server..."
find "$ROOT/shared/src/main/java" "$ROOT/server/src/main/java" -name "*.java" > "$BUILD/server-sources.txt"
javac -source 1.8 -target 1.8 -Xlint:-options \
  -d "$BUILD/server-classes" \
  @"$BUILD/server-sources.txt"
jar cfe "$ROOT/out/frost-ember-server.jar" com.frostember.server.ServerMain -C "$BUILD/server-classes" .

echo "[5/7] Converting bytecode to DEX via d8..."
d8 --release --min-api 24 --lib "$ANDROID_JAR" \
  --output "$BUILD/dex" \
  $(find "$BUILD/classes" -name "*.class") \
  "$GDX_JAR" \
  "$GDX_JNIGEN_JAR" \
  "$GDX_ANDROID_JAR"

echo "[6/7] Packaging 1GB+ 16KB-aligned 3D/1440p APK..."
python3 "$ROOT/scripts/package_aligned_apk.py" pack \
  "$BUILD/resources.ap_" \
  "$BUILD/dex/classes.dex" \
  "$BUILD/lib" \
  "$ROOT/android/assets" \
  "$BUILD/unsigned.apk" \
  "$GDX_JAR" \
  "$GDX_JNIGEN_JAR" \
  "$GDX_ANDROID_JAR"

echo "[7/7] Signing APK with debug keystore via apksigner..."
KEYSTORE="$DEPS/debug.keystore"
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -v -keystore "$KEYSTORE" -storepass android \
    -alias androiddebugkey -keypass android \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US"
fi

APKSIGNER_JAR="/data/data/ai.antigem/files/usr/share/java/apksigner.jar"
if [ -f "$APKSIGNER_JAR" ]; then
  java -Xmx1024m -jar "$APKSIGNER_JAR" sign \
    --ks "$KEYSTORE" \
    --ks-pass pass:android \
    --key-pass pass:android \
    --ks-key-alias androiddebugkey \
    --v1-signing-enabled true \
    --v2-signing-enabled true \
    --v3-signing-enabled true \
    --out "$ROOT/out/FrostAndEmberARPG-debug.apk" \
    "$BUILD/unsigned.apk"
  java -Xmx768m -jar "$APKSIGNER_JAR" verify --verbose "$ROOT/out/FrostAndEmberARPG-debug.apk"
else
  apksigner sign \
    --ks "$KEYSTORE" \
    --ks-pass pass:android \
    --key-pass pass:android \
    --ks-key-alias androiddebugkey \
    --v1-signing-enabled true \
    --v2-signing-enabled true \
    --v3-signing-enabled true \
    --out "$ROOT/out/FrostAndEmberARPG-debug.apk" \
    "$BUILD/unsigned.apk"
  apksigner verify --verbose "$ROOT/out/FrostAndEmberARPG-debug.apk"
fi
rm -f "$BUILD/unsigned.apk"
ls -lh "$ROOT/out/FrostAndEmberARPG-debug.apk" "$ROOT/out/frost-ember-server.jar"
