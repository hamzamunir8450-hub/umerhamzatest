#!/usr/bin/env bash
# Builds tiny fake apps with real package names (foodpanda, Amazon, ...) for the emulator tests.
# Usage: make-dummy-apks.sh OUTDIR pkg1 pkg2 ...
set -euo pipefail
OUT=$1; shift
BT="$ANDROID_HOME/build-tools/$(ls "$ANDROID_HOME/build-tools" | sort -V | tail -1)"
PLAT="$ANDROID_HOME/platforms/$(ls "$ANDROID_HOME/platforms" | sort -V | tail -1)"
JAR="$PLAT/android.jar"
W=$(mktemp -d)
mkdir -p "$OUT" "$W/classes" "$W/dex"
javac -source 8 -target 8 -cp "$JAR" -d "$W/classes" "$(dirname "$0")/dummy/Main.java" 2>/dev/null
"$BT/d8" --min-api 26 --lib "$JAR" --output "$W/dex" "$W/classes/dummy/Main.class"
KS="$HOME/.android/debug.keystore"
[ -f "$KS" ] || keytool -genkeypair -keystore "$KS" -storepass android -keypass android -alias androiddebugkey \
  -dname "CN=Android Debug,O=Android,C=US" -keyalg RSA -validity 10000 >/dev/null
for PKG in "$@"; do
  D="$W/$PKG"; mkdir -p "$D"
  cat > "$D/AndroidManifest.xml" <<M
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="$PKG">
  <application android:label="$PKG">
    <activity android:name="dummy.Main" android:exported="true">
      <intent-filter>
        <action android:name="android.intent.action.MAIN" />
        <category android:name="android.intent.category.LAUNCHER" />
      </intent-filter>
    </activity>
  </application>
</manifest>
M
  "$BT/aapt2" link -o "$D/base.apk" -I "$JAR" --manifest "$D/AndroidManifest.xml" --min-sdk-version 26 --target-sdk-version 34
  (cd "$W/dex" && zip -q -j "$D/base.apk" classes.dex)
  "$BT/zipalign" -f 4 "$D/base.apk" "$D/aligned.apk"
  "$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --out "$OUT/$PKG.apk" "$D/aligned.apk"
  echo "made $OUT/$PKG.apk"
done
