#!/bin/bash
# Fabrique l'APK sur Ubuntu 24.04, sans Gradle ni bibliothèque externe.
# sudo apt install default-jdk-headless android-sdk-platform-23 aapt apksigner zipalign dalvik-exchange
# Usage : CLE=fichier.jks MDP_FICHIER=mot-de-passe.txt ./build.sh
set -euo pipefail
cd "$(dirname "$0")"
A=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf out; mkdir -p out/{gen,cls,test}
aapt package -f -m -J out/gen -M AndroidManifest.xml -S res -I $A -F out/base.apk
javac -nowarn -encoding UTF-8 -source 8 -target 8 -bootclasspath $A -d out/cls src/fr/panierliens/*.java out/gen/fr/panierliens/R.java
javac -nowarn -encoding UTF-8 -d out/test src/fr/panierliens/{Item,Links,Html,Net,Export,Classeur,Sauvegarde}.java test/fr/panierliens/Tests.java
java -Dfile.encoding=UTF-8 -cp out/test fr.panierliens.Tests out/apercu.html
dalvik-exchange --dex --min-sdk-version=26 --output=out/classes.dex out/cls
(cd out && zip -q -X base.apk classes.dex)
zipalign -f 4 out/base.apk out/aligne.apk
apksigner sign --ks "$CLE" --ks-pass "file:$MDP_FICHIER" --min-sdk-version 26 --out out/PanierLiens.apk out/aligne.apk
apksigner verify --verbose --min-sdk-version 26 out/PanierLiens.apk
