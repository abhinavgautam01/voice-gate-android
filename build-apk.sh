#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_JAR:?Path to Android 35 android.jar}"
: "${BUILD_TOOLS:?Path to Android build-tools 35.0.0 directory}"
: "${KOTLIN_STDLIB:?Path to kotlin-stdlib-2.0.21.jar}"
: "${APK_KEYSTORE:?Path to a developer-owned signing keystore}"
: "${APK_STORE_PASS:?Signing keystore password through environment}"
export APK_STORE_PASS
out="$PWD/out"
mkdir -p "$out"/{classes,dex,package/assets,package/lib/arm64-v8a}
base=https://github.com/k2-fsa/sherpa-onnx/releases/download
[ -f out/sherpa.aar ] || curl -fLSs --retry 2 "$base/v1.12.39/sherpa-onnx-1.12.39.aar" -o out/sherpa.aar
[ -f out/speaker.onnx ] || curl -fLSs --retry 2 "$base/speaker-recongition-models/3dspeaker_speech_eres2net_base_sv_zh-cn_3dspeaker_16k.onnx" -o out/speaker.onnx
sha256sum -c <<'HASH'
d228a731ec3125170c962e2d52ad3fe012f3616e5047a87e2743d851d69c176d  out/sherpa.aar
f1ee61be04000b50392a63442e5dd9feaea7e81dddd494d3647cf1c3d88a1498  out/speaker.onnx
HASH
unzip -p out/sherpa.aar classes.jar > out/sherpa.jar
for path in $(unzip -Z1 out/sherpa.aar | grep '^jni/arm64-v8a/.*\.so$'); do unzip -p out/sherpa.aar "$path" > "out/package/lib/arm64-v8a/${path##*/}"; done
cp out/speaker.onnx out/package/assets/speaker.onnx
mkdir -p out/package/assets/notices
cp THIRD_PARTY_SHERPA_LICENSE out/package/assets/notices/sherpa-onnx.txt
cp THIRD_PARTY_NOTICES.md out/package/assets/notices/dependencies.md
javac --release 8 -cp "$ANDROID_JAR:$KOTLIN_STDLIB:out/sherpa.jar" -d out/classes $(find app/src/main/java -name '*.java')
jar cf out/app.jar -C out/classes .
"$BUILD_TOOLS/d8" --release --min-api 26 --lib "$ANDROID_JAR" --output out/dex out/app.jar out/sherpa.jar "$KOTLIN_STDLIB"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest app/src/main/AndroidManifest.xml -o out/unsigned.apk
cp out/dex/classes*.dex out/package/
(cd out/package && zip -q -0 -r ../unsigned.apk .)
"$BUILD_TOOLS/zipalign" -f -P 16 4 out/unsigned.apk out/aligned.apk
"$BUILD_TOOLS/apksigner" sign --ks "$APK_KEYSTORE" --ks-pass env:APK_STORE_PASS --out out/VoiceGate-0.1.0-arm64.apk out/aligned.apk
"$BUILD_TOOLS/apksigner" verify --verbose out/VoiceGate-0.1.0-arm64.apk
"$BUILD_TOOLS/zipalign" -c -P 16 4 out/VoiceGate-0.1.0-arm64.apk
