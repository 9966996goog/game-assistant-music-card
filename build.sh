#!/usr/bin/env bash
# 游戏助手音乐卡片 LSPosed 模块 手写打包：纯 Java、零第三方依赖。
# Xposed API 用 stub/ 里的最小桩源码只参与编译，不打包进 dex（运行时由 LSPosed 提供）。
set -euo pipefail
cd "$(dirname "$0")"

TOOLCHAIN="$HOME/workspace/toolchain"
export JAVA_HOME="$TOOLCHAIN/jdk17"
BT="$TOOLCHAIN/android-sdk/build-tools/37.0.0"
ANDROID_JAR="$TOOLCHAIN/android-sdk/platforms/android-37.1/android.jar"
unset JAVA_TOOL_OPTIONS || true
export PATH="$JAVA_HOME/bin:$PATH"

VERSION="${1:-0.01}"
OUT="out"
APK_EN="$OUT/game-assistant-music-v$VERSION.apk"
APK="$OUT/游戏助手音乐卡片v$VERSION.apk"
KEYSTORE="game-assistant-music.keystore"
rm -rf "$OUT/build"
mkdir -p "$OUT/build/gen" "$OUT/build/classes" "$OUT/build/stub-classes" "$OUT/build/dex"

echo "[1/6] aapt2 compile 资源"
"$BT/aapt2" compile --dir res -o "$OUT/build/res.zip"

echo "[2/6] aapt2 link 生成未签名 APK + R.java（带 assets/xposed_init）"
"$BT/aapt2" link -o "$OUT/build/unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml \
  --java "$OUT/build/gen" \
  -A assets \
  "$OUT/build/res.zip"

echo "[3/6] javac 编译 Xposed stub（只编译不打包）"
find stub -name "*.java" > "$OUT/build/stub-sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR" \
  -d "$OUT/build/stub-classes" @"$OUT/build/stub-sources.txt"

echo "[4/6] javac 编译模块源码"
find src "$OUT/build/gen" -name "*.java" > "$OUT/build/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR" \
  -cp "$OUT/build/stub-classes" \
  -d "$OUT/build/classes" @"$OUT/build/sources.txt"

echo "[5/6] d8 转 dex（只有模块自己的类）+ zipalign"
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$OUT/build/dex" \
  $(find "$OUT/build/classes" -name "*.class")
cp "$OUT/build/unsigned.apk" "$OUT/build/with-dex.apk"
(cd "$OUT/build/dex" && zip -q ../with-dex.apk classes.dex)
"$BT/zipalign" -f 4 "$OUT/build/with-dex.apk" "$OUT/build/aligned.apk"

echo "[6/6] apksigner 签名（keystore 生成一次、以后复用）"
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -keystore "$KEYSTORE" -alias game-assistant-music \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass ${KEYSTORE_PASSWORD:-change-me} -keypass ${KEYSTORE_PASSWORD:-change-me} \
    -dname "CN=Game Assistant Music, O=996, C=CN" >/dev/null
  echo "已生成签名文件 $KEYSTORE（别删、别外发）"
fi
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:${KEYSTORE_PASSWORD:-change-me} \
  --key-pass pass:${KEYSTORE_PASSWORD:-change-me} --out "$APK_EN" "$OUT/build/aligned.apk"
"$BT/apksigner" verify "$APK_EN"
cp "$APK_EN" "$APK"

echo "完成：$APK ($(du -h "$APK" | cut -f1))"
