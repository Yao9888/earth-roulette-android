#!/bin/bash
# 手工构建（无 Gradle）：aapt2 编译资源 -> javac -> d8 -> 打包 -> zipalign -> debug 签名
set -e
cd "$(dirname "$0")"
# 工具链：默认用本机既有目录；换机器时设 TOOLS 指向含 jdk/ 与 android-sdk/ 的目录
TOOLS="${TOOLS:-$PWD/../xiaokou-changkai/tools}"
export JAVA_HOME="${JAVA_HOME:-$TOOLS/jdk}"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$TOOLS/android-sdk/build-tools/34.0.0"
ANDROID_JAR="$TOOLS/android-sdk/platforms/android-34/android.jar"
SRC="app/src/main"
OUT="build"
# 前置检查：EarthBox.html 不入库，须先按 README 从 earth-roulette releases 下载放入 assets
if [ ! -f "$SRC/assets/EarthBox.html" ]; then
  echo "缺少 $SRC/assets/EarthBox.html：请从 https://github.com/Yao9888/earth-roulette/releases 下载最新 EarthBox.html 放入该路径（见 README）" >&2; exit 1
fi
# 图标以 base64 文本入库，构建前还原 PNG（已存在则跳过）
for f in icons-base64/*.b64.txt; do
  n=$(basename "$f" .b64.txt); img=$(echo "$n" | sed 's/.*-ic_launcher/ic_launcher/')
  # n 形如 mipmap-hdpi-ic_launcher.png -> 目录 mipmap-hdpi
  dir=$(echo "$n" | sed 's/-ic_launcher.*//')
  mkdir -p "$SRC/res/$dir"
  [ -f "$SRC/res/$dir/$img" ] || base64 -d "$f" > "$SRC/res/$dir/$img"
done
rm -rf "$OUT" && mkdir -p "$OUT/res" "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "[1/6] 编译资源"
"$BT/aapt2" compile --dir "$SRC/res" -o "$OUT/res.zip"

echo "[2/6] 链接资源，生成 R.java 和未签名 APK 骨架"
"$BT/aapt2" link -o "$OUT/app-unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$SRC/AndroidManifest.xml" \
  --java "$OUT/gen" \
  -A "$SRC/assets" \
  --min-sdk-version 24 --target-sdk-version 34 \
  --version-code 36 --version-name "32.4" \
  "$OUT/res.zip"

echo "[3/6] 编译 Java"
find "$SRC/java" "$OUT/gen" -name "*.java" > "$OUT/sources.txt"
"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 17 -target 17 \
  -cp "$ANDROID_JAR" -d "$OUT/classes" @"$OUT/sources.txt"

echo "[4/6] 转 dex"
"$BT/d8" --lib "$ANDROID_JAR" --min-api 24 --output "$OUT/dex" \
  $(find "$OUT/classes" -name "*.class")

echo "[5/6] 合并 dex 并对齐"
cd "$OUT/dex" && zip -q ../app-unsigned.apk classes.dex && cd ../..
"$BT/zipalign" -f 4 "$OUT/app-unsigned.apk" "$OUT/app-aligned.apk"

echo "[6/6] debug 签名"
if [ ! -f debug.keystore ]; then
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore debug.keystore \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass android -keypass android \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks debug.keystore --ks-pass pass:android \
  --key-pass pass:android --out "earth-roulette.apk" "$OUT/app-aligned.apk"

echo "完成: $PWD/earth-roulette.apk"
ls -lh earth-roulette.apk
