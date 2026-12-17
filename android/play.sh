#!/bin/bash
# Build the Google Play bundle (AAB) of BT Priority, package aitechdad.btpriority (AI Tech Dad, 2026-12-13; the Java code
# stays in greenmoon.btpriority). Reads the key with sudo -n.
# Needs build-tools;36.0.0, platforms;android-36 and ~/Android/tools/bundletool.jar. Output: build/play/app.aab
# Shizuku's client library (libs/, Apache 2.0) and Google's in-app update (libs/play, the ⟳ dot) go in with the app.
# Signed with ../data/play-upload.ks + ../data/play-upload.pass (root-only, not in git).
set -e
cd "$(dirname "$0")"
ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
BT="$ANDROID_HOME/build-tools/36.0.0"
JAR="$ANDROID_HOME/platforms/android-36/android.jar"
[ -x "$HOME/jdk17/bin/java" ] && export JAVA_HOME="$HOME/jdk17" PATH="$HOME/jdk17/bin:$PATH"
P=build/play
rm -rf $P && mkdir -p $P/gen $P/classes $P/base/manifest $P/base/dex
VC=$(grep -o 'versionCode="[0-9]*"' AndroidManifest.xml | grep -o '[0-9]*')
VN=$(grep -o 'versionName="[^"]*"' AndroidManifest.xml | cut -d'"' -f2)
LIBS=$(ls libs/*.jar libs/play/*.jar | tr '\n' ':')

"$BT/aapt2" compile --dir res -o $P/res.zip
"$BT/aapt2" link --proto-format -o $P/linked.zip -I "$JAR" --manifest AndroidManifest.xml $P/res.zip --java $P/gen \
    --rename-manifest-package aitechdad.btpriority --rename-instrumentation-target-package aitechdad.btpriority
javac --release 17 -nowarn -Xlint:-options -cp "$JAR:$LIBS" -d $P/classes src/greenmoon/btpriority/*.java \
    $P/gen/greenmoon/btpriority/R.java
"$BT/d8" --release --lib "$JAR" --min-api 31 --output $P/base/dex $(find $P/classes -name "*.class") libs/*.jar libs/play/*.jar

( cd $P/base && unzip -q ../linked.zip && mv AndroidManifest.xml manifest/ && zip -qr ../base.zip . )
java -jar "$HOME/Android/tools/bundletool.jar" build-bundle --modules=$P/base.zip --output=$P/app.aab
KS=$(mktemp -d); trap 'rm -rf "$KS"' EXIT
sudo -n cat ../data/play-upload.ks > "$KS/k.ks"; export PASS=$(sudo -n cat ../data/play-upload.pass)
jarsigner -keystore "$KS/k.ks" -storepass:env PASS $P/app.aab upload >/dev/null
echo "DONE -> $P/app.aab ($VN, code $VC)"
