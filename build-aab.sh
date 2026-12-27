#!/usr/bin/env bash
# Build a signed Android App Bundle (.aab) for Google Play without Gradle.
# Required environment:
#   UPLOAD_KEYSTORE       path to the upload keystore (never commit it)
#   UPLOAD_KEY_ALIAS      key alias, e.g. upload
#   UPLOAD_KEYSTORE_PASS  keystore/key password (never commit it)
# Optional:
#   ANDROID_HOME          Android SDK root (default ~/android)
#   BUNDLETOOL_JAR        bundletool jar (default ~/tools/bundletool.jar)
#   JAVA_HOME             JDK 17 home; java/keytool/jarsigner must be on PATH
set -euo pipefail
: "${UPLOAD_KEYSTORE:?set UPLOAD_KEYSTORE to the upload keystore path}"
: "${UPLOAD_KEY_ALIAS:?set UPLOAD_KEY_ALIAS}"
: "${UPLOAD_KEYSTORE_PASS:?set UPLOAD_KEYSTORE_PASS}"
sdk=${ANDROID_HOME:-$HOME/android}
bin="$sdk/build-tools/36.0.0"
api="$sdk/platforms/android-36/android.jar"
bundletool=${BUNDLETOOL_JAR:-$HOME/tools/bundletool.jar}
out=build
rm -rf "$out/aab"
mkdir -p "$out"/{classes,dex,aab/base/{manifest,dex,res}}
javac --release 8 -encoding UTF-8 -cp "$api" -d "$out/classes" src/id/febby/songleng/*.java
"$bin/d8" --min-api 23 --lib "$api" --output "$out/dex" "$out"/classes/id/febby/songleng/*.class
"$bin/aapt2" compile --dir res -o "$out/res.zip"
"$bin/aapt2" link --proto-format -I "$api" --manifest AndroidManifest.xml \
    -o "$out/aab/linked.zip" "$out/res.zip"
(cd "$out/aab/base" && unzip -qo ../linked.zip)
# aapt2 proto link emits AndroidManifest.xml at the root; bundletool wants it under manifest/
mv "$out/aab/base/AndroidManifest.xml" "$out/aab/base/manifest/AndroidManifest.xml"
cp "$out/dex/classes.dex" "$out/aab/base/dex/classes.dex"
(cd "$out/aab/base" && zip -qr ../base.zip manifest dex res resources.pb)
java -jar "$bundletool" build-bundle --modules="$out/aab/base.zip" \
    --output="$out/aab/unsigned.aab" --overwrite
jarsigner -keystore "$UPLOAD_KEYSTORE" -storepass "$UPLOAD_KEYSTORE_PASS" \
    -keypass "$UPLOAD_KEYSTORE_PASS" -signedjar "$out/SONG-LENG.aab" \
    "$out/aab/unsigned.aab" "$UPLOAD_KEY_ALIAS"
jarsigner -verify "$out/SONG-LENG.aab"
echo "AAB: $out/SONG-LENG.aab"
