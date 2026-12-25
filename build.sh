#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk=${ANDROID_SDK_ROOT:-"$HOME/Android/Sdk"}
tools=${FLIP_TOOLS:-"$sdk/build-tools/35.0.0"}
platform=${FLIP_PLATFORM:-"$sdk/platforms/android-35/android.jar"}
out=build
mkdir -p "$out"/{gen,classes}
"$tools/aapt2" compile --dir res -o "$out/res.zip"
"$tools/aapt2" link -o "$out/resources.apk" -I "$platform" --manifest AndroidManifest.xml \
    --java "$out/gen" "$out/res.zip"
sources=("$out"/gen/dev/z0/flip/R.java src/dev/z0/flip/*.java)
if command -v javac >/dev/null; then
    javac --release 11 -classpath "$platform" -d "$out/classes" "${sources[@]}"
else
    java -jar "${ECJ_JAR:?Install a JDK or specify ECJ_JAR}" -1.8 -proc:none -nowarn \
        -bootclasspath "$platform:$tools/core-lambda-stubs.jar" -d "$out/classes" "${sources[@]}"
fi
(cd "$out/classes" && zip -qr ../code.jar .)
"$tools/d8" --min-api 31 --lib "$platform" --output "$out" "$out/code.jar"
cp "$out/resources.apk" "$out/app.apk"
zip -qj "$out/app.apk" "$out/classes.dex"
"$tools/zipalign" -f 4 "$out/app.apk" "$out/aligned.apk"
key="$HOME/.android/debug.keystore"
if [[ ! -f "$key" ]]; then
    mkdir -p "$HOME/.android"
    keytool -genkeypair -keystore "$key" -storepass android -alias androiddebugkey \
        -keypass android -keyalg RSA -validity 10000 -dname "CN=Android Debug"
fi
"$tools/apksigner" sign --ks "$key" --ks-pass pass:android --out Flip.apk "$out/aligned.apk"
"$tools/apksigner" verify Flip.apk
