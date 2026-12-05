#!/bin/sh
# Builds tailscale-auto.apk without Gradle. Usage: ./build.sh [install]
set -eu
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
BT="$SDK/build-tools/35.0.0"
JAR="$SDK/platforms/android-36/android.jar"
rm -rf build && mkdir -p build/gen build/classes build/dex
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml --min-sdk-version 31 \
    --target-sdk-version 35 --java build/gen -o build/unsigned.apk build/res.zip
javac -nowarn --release 17 -cp "$JAR" -d build/classes $(find src build/gen -name '*.java')
"$BT/d8" --min-api 31 --lib "$JAR" --output build/dex $(find build/classes -name '*.class')
(cd build/dex && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
[ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storepass android \
    -keypass android -alias key -keyalg RSA -keysize 2048 -validity 10000 -dname CN=local
"$BT/apksigner" sign --ks debug.keystore --ks-pass pass:android --out tailscale-auto.apk build/aligned.apk
echo "OK: $PWD/tailscale-auto.apk"
[ "${1:-}" != install ] || adb install -r tailscale-auto.apk
