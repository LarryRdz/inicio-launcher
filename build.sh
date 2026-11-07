#!/usr/bin/env bash
# Compila Inicio sin Gradle (aapt2 + javac + d8) dentro de Docker. Resultado: out/inicio.apk
set -e
cd "$(dirname "$0")"
VC=${VC:-$(date +%y%m%d%H)}   # versionCode creciente
docker build -q -t inicio-build . >/dev/null
docker run --rm -u "$(id -u):$(id -g)" -e VC="$VC" -v "$PWD":/w:Z -v "$PWD/../.sdk":/sdk:Z -w /w inicio-build bash -c '
set -e
BT=/sdk/build-tools/34.0.0; JAR=/sdk/platforms/android-34/android.jar
rm -rf out/tmp && mkdir -p out/tmp/{gen,classes,dex}
$BT/aapt2 compile --dir res -o out/tmp/res.zip
$BT/aapt2 link -I $JAR --manifest AndroidManifest.xml -o out/tmp/base.apk out/tmp/res.zip \
  --java out/tmp/gen --min-sdk-version 26 --target-sdk-version 28 --version-code $VC --version-name 1.0.$VC
javac -nowarn -Xlint:-options -source 8 -target 8 -bootclasspath $JAR -classpath $BT/core-lambda-stubs.jar -d out/tmp/classes $(find src out/tmp/gen -name "*.java")
$BT/d8 --release --min-api 26 --lib $JAR --output out/tmp/dex $(find out/tmp/classes -name "*.class")
cp out/tmp/base.apk out/tmp/unsigned.apk
(cd out/tmp/dex && zip -q ../unsigned.apk classes.dex)
$BT/zipalign -f 4 out/tmp/unsigned.apk out/tmp/aligned.apk
[ -f inicio.keystore ] || keytool -genkeypair -keystore inicio.keystore -storepass inicio -keypass inicio -alias inicio \
  -keyalg RSA -keysize 2048 -validity 36500 -dname "CN=Inicio" >/dev/null 2>&1
$BT/apksigner sign --ks inicio.keystore --ks-pass pass:inicio --out out/inicio.apk out/tmp/aligned.apk
rm -rf out/tmp
'
ls -la out/inicio.apk
