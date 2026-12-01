#!/usr/bin/env bash
# Builds and signs the Our Planner APK without Gradle.
# Usage: app/build.sh <versionCode> <versionName>
# Env: ANDROID_HOME, KEYSTORE (path), KEYSTORE_PASSWORD, KEY_PASSWORD, KEY_ALIAS (default ourplanner)
set -euo pipefail
cd "$(dirname "$0")"
CODE="${1:?versionCode}"; NAME="${2:?versionName}"
BT="$ANDROID_HOME/build-tools/35.0.0"; AJ="$ANDROID_HOME/platforms/android-35/android.jar"
rm -rf build && mkdir -p build/res build/gen build/cls build/dex build/assets
cp ../web/public/index.html build/assets/index.html
sed -E "s/android:versionCode=\"[0-9]+\"/android:versionCode=\"$CODE\"/; s/android:versionName=\"[^\"]+\"/android:versionName=\"$NAME\"/" AndroidManifest.xml > build/AndroidManifest.xml
"$BT/aapt2" compile --dir res -o build/res/res.zip
"$BT/aapt2" link -o build/base.apk -I "$AJ" --manifest build/AndroidManifest.xml -A build/assets --java build/gen build/res/res.zip
javac -source 11 -target 11 -nowarn -cp "$AJ" -d build/cls $(find src build/gen -name '*.java')
"$BT/d8" --release --min-api 24 --lib "$AJ" --output build/dex $(find build/cls -name '*.class')
cp build/base.apk build/unsigned.apk && (cd build/dex && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-key-alias "${KEY_ALIAS:-ourplanner}" \
  --ks-pass env:KEYSTORE_PASSWORD --key-pass env:KEY_PASSWORD --out build/OurPlanner.apk build/aligned.apk
"$BT/apksigner" verify build/OurPlanner.apk
echo "{\"code\":$CODE,\"name\":\"$NAME\"}" > build/version.json
echo "Built build/OurPlanner.apk ($NAME, code $CODE)"
