#!/usr/bin/env bash
# Build the APK on Termux (or any Linux with JDK + Android platform jar).
#
# Termux's native aapt2 from the x86_64 Android SDK cannot run on ARM, so this
# script uses Termux's aapt v1 for resources, then d8/apksigner (Java) for dex
# and signing.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK" ]; then
  echo "请设置 ANDROID_HOME（需要 platforms/android-33/android.jar）" >&2
  exit 1
fi

PLATFORM="${ANDROID_PLATFORM:-$SDK/platforms/android-33/android.jar}"
BT="${BUILD_TOOLS:-$SDK/build-tools/33.0.2}"
D8_JAR="${D8_JAR:-$BT/lib/d8.jar}"
APKSIGNER_JAR="${APKSIGNER_JAR:-$BT/lib/apksigner.jar}"
XPOSED_JAR="${XPOSED_JAR:-$ROOT/tools/api-82.jar}"

if [ ! -f "$PLATFORM" ]; then
  echo "找不到 android.jar: $PLATFORM" >&2
  exit 1
fi

AAPT="${AAPT:-$(command -v aapt || true)}"
if [ -z "$AAPT" ]; then
  echo "找不到 aapt。Termux 请先: pkg install aapt" >&2
  exit 1
fi

if [ -n "${JAVA_HOME:-}" ]; then
  JAVAC="$JAVA_HOME/bin/javac"
  JAVA="$JAVA_HOME/bin/java"
  JAR="$JAVA_HOME/bin/jar"
  KEYTOOL="$JAVA_HOME/bin/keytool"
else
  JAVAC="$(command -v javac)"
  JAVA="$(command -v java)"
  JAR="$(command -v jar)"
  KEYTOOL="$(command -v keytool)"
fi

if [ ! -f "$XPOSED_JAR" ]; then
  mkdir -p "$ROOT/tools"
  echo "下载 Xposed API 82 ..."
  curl -L --fail -o "$XPOSED_JAR" \
    "https://api.xposed.info/de/robv/android/xposed/api/82/api-82.jar"
fi

OUT="$ROOT/build-termux"
rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "1/6 manifest + resources"
sed 's/<manifest /<manifest package="com.stellasnow" /' \
  app/src/main/AndroidManifest.xml > "$OUT/AndroidManifest.xml"
"$AAPT" package -f \
  -M "$OUT/AndroidManifest.xml" \
  -S app/src/main/res \
  -A app/src/main/assets \
  -I "$PLATFORM" \
  -J "$OUT/gen" \
  -F "$OUT/base.apk" \
  --min-sdk-version 29 \
  --target-sdk-version 33 \
  --version-code 1 \
  --version-name 0.1.0

echo "2/6 javac"
find app/src/main/java -name '*.java' -print > "$OUT/sources.txt"
"$JAVAC" -encoding UTF-8 -source 8 -target 8 \
  -classpath "$PLATFORM:$XPOSED_JAR" \
  -d "$OUT/classes" \
  "@$OUT/sources.txt"

echo "3/6 d8"
"$JAR" cf "$OUT/classes.jar" -C "$OUT/classes" .
if [ -f "$D8_JAR" ]; then
  "$JAVA" -cp "$D8_JAR" com.android.tools.r8.D8 \
    --lib "$PLATFORM" --lib "$XPOSED_JAR" --min-api 29 \
    --output "$OUT/dex" "$OUT/classes.jar"
elif command -v dx >/dev/null 2>&1; then
  dx --dex --min-sdk-version=29 --output="$OUT/dex/classes.dex" "$OUT/classes.jar"
else
  echo "找不到 d8.jar 或 dx；请把 build-tools 33.0.2 的 lib/d8.jar 放到 $D8_JAR" >&2
  exit 1
fi

echo "4/6 package"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
"$JAR" uf "$OUT/unsigned.apk" -C "$OUT/dex" classes.dex
SIGN_IN="$OUT/unsigned.apk"
if command -v zipalign >/dev/null 2>&1; then
  zipalign -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
  SIGN_IN="$OUT/aligned.apk"
fi

echo "5/6 keystore"
if [ ! -f "$OUT/debug.keystore" ]; then
  "$KEYTOOL" -genkeypair \
    -keystore "$OUT/debug.keystore" \
    -storepass android -keypass android \
    -alias androiddebugkey \
    -dname "CN=Android Debug,O=Android,C=US" \
    -keyalg RSA -keysize 2048 -validity 10000
fi

echo "6/6 sign"
if command -v apksigner >/dev/null 2>&1; then
  apksigner sign --ks "$OUT/debug.keystore" \
    --ks-pass pass:android --key-pass pass:android \
    --out "$ROOT/StellaSnow-debug.apk" "$SIGN_IN"
elif [ -f "$APKSIGNER_JAR" ]; then
  "$JAVA" -jar "$APKSIGNER_JAR" sign --ks "$OUT/debug.keystore" \
    --ks-pass pass:android --key-pass pass:android \
    --out "$ROOT/StellaSnow-debug.apk" "$SIGN_IN"
else
  echo "找不到 apksigner；请安装 apksigner 或提供 $APKSIGNER_JAR" >&2
  exit 1
fi

echo "完成: $ROOT/StellaSnow-debug.apk"
