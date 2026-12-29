#!/bin/bash
# Usage: ./build.sh [https://yourname.github.io/yourrepo/]   -> ReadAndReason.apk
# Needs (Ubuntu): default-jdk-headless aapt apksigner zipalign dalvik-exchange android-sdk-platform-23
set -euo pipefail
cd "$(dirname "$0")"
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
B=$(mktemp -d); trap 'rm -rf "$B"' EXIT
mkdir -p "$B/classes" "$B/assets/site"
cp ../site/index.html ../site/demo.json "$B/assets/site/"
mkdir "$B/assets/site/data"; echo '[]' > "$B/assets/site/data/index.json"
echo "${1:-}" > "$B/assets/site_url.txt"
javac -nowarn --release 8 -cp "$JAR" -d "$B/classes" src/bd/readreason/*.java
dalvik-exchange --dex --output="$B/classes.dex" "$B/classes"
aapt package -f -M AndroidManifest.xml -S res -A "$B/assets" -I "$JAR" -F "$B/raw.apk"
(cd "$B" && zip -q raw.apk classes.dex)
zipalign -f 4 "$B/raw.apk" "$B/aligned.apk"
# Keep release.keystore: Android only installs an update signed with the same key.
[ -f release.keystore ] || keytool -genkeypair -keystore release.keystore -storepass readreason -keypass readreason \
  -alias app -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Read and Reason"
apksigner sign --ks release.keystore --ks-pass pass:readreason --out ReadAndReason.apk "$B/aligned.apk"
rm -f ReadAndReason.apk.idsig
