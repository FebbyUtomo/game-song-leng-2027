#!/usr/bin/env bash
set -euo pipefail
sdk=${ANDROID_HOME:-$HOME/android}
bin="$sdk/build-tools/35.0.0"
api="$sdk/platforms/android-35/android.jar"
out=build
mkdir -p "$out"/{classes,dex}
javac --release 8 -encoding UTF-8 -cp "$api" -d "$out/classes" src/id/febby/songleng/*.java
"$bin/d8" --min-api 23 --lib "$api" --output "$out/dex" "$out"/classes/id/febby/songleng/*.class
"$bin/aapt2" compile --dir res -o "$out/res.zip"
"$bin/aapt2" link -I "$api" --manifest AndroidManifest.xml -o "$out/app.apk" "$out/res.zip"
zip -qj "$out/app.apk" "$out/dex/classes.dex"
"$bin/zipalign" -f 4 "$out/app.apk" "$out/aligned.apk"
key="$HOME/.android/debug.keystore"
if [[ ! -f "$key" ]]; then
    mkdir -p "$HOME/.android"
    keytool -genkeypair -keystore "$key" -storepass android -keypass android \
        -alias androiddebugkey -dname "CN=Android Debug,O=Android,C=US" -keyalg RSA -keysize 2048 -validity 10000
fi
"$bin/apksigner" sign --ks "$key" --ks-pass pass:android --out "$out/SONG-LENG.apk" "$out/aligned.apk"
"$bin/apksigner" verify --verbose "$out/SONG-LENG.apk"
