#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

# Toolchain local (baixado em tools/): Temurin JDK 17 + Android SDK 34.
export JAVA_HOME="${JAVA_HOME:-$PWD/tools/jdk}"
export ANDROID_HOME="${ANDROID_HOME:-$PWD/tools/android-sdk}"
export PATH="$JAVA_HOME/bin:$PATH"

BT="$ANDROID_HOME/build-tools/34.0.0"
ANDROID_JAR="$ANDROID_HOME/platforms/android-34/android.jar"
SRC="app/src/main/java/br/com/antonio/sanderoatuadores"
TEST_SRC="app/src/test/java/br/com/antonio/sanderoatuadores"
BUILD="build"
DIST="dist"
APK_NAME="sandero-scan-debug.apk"

rm -rf "$BUILD"
mkdir -p "$BUILD/classes" "$BUILD/test-classes" "$BUILD/dex" "$DIST"

echo "== Auditoria de clicáveis =="
python3 tools/audit_clickables.py

echo "== Testes do parser (JVM) =="
javac -encoding UTF-8 -d "$BUILD/test-classes" \
  "$SRC/ObdParser.java" "$SRC/ActuatorCatalog.java" "$SRC/TestSession.java" "$SRC/CylinderStatus.java" \
  "$SRC/DataSnapshot.java" "$SRC/DiagnosticInterpreter.java" "$SRC/ReportBuilder.java" "$SRC/SensorCatalog.java" "$SRC/V42SensorCatalog.java" "$SRC/BluetoothChoiceState.java" "$SRC/ElmTransport.java" "$SRC/AsyncLogBuffer.java" "$SRC/RenaultCanProfiles.java" "$SRC/CommandPolicy.java" "$SRC/TerminalPolicy.java" "$SRC/UchCatalog.java" "$SRC/UchStandardReview.java" "$SRC/MileageLog.java" "$SRC/ChartSeries.java" "$SRC/DdtDefinition.java" "$SRC/MiniJson.java" "$SRC/EmbeddedDefinitions.java" "$SRC/UpdateManifest.java" \
  "$TEST_SRC/ObdParserTest.java"
java -cp "$BUILD/test-classes" br.com.antonio.sanderoatuadores.ObdParserTest app/src/main/assets

echo "== Compilando aplicativo =="
javac -encoding UTF-8 -source 8 -target 8 -classpath "$ANDROID_JAR" \
  -d "$BUILD/classes" "$SRC"/*.java

echo "== Gerando DEX =="
"$BT/d8" --lib "$ANDROID_JAR" --output "$BUILD/dex" "$BUILD/classes/br/com/antonio/sanderoatuadores"/*.class

echo "== Compilando recursos (icone do aplicativo) =="
mkdir -p "$BUILD/res"
"$BT/aapt2" compile --dir app/src/main/res -o "$BUILD/res/res.zip"

echo "== Empacotando APK =="
"$BT/aapt2" link -o "$BUILD/unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest app/src/main/AndroidManifest.xml \
  -A app/src/main/assets \
  --min-sdk-version 26 --target-sdk-version 34 \
  "$BUILD/res/res.zip"
(cd "$BUILD/dex" && zip -q "../unsigned.apk" classes.dex)
"$BT/zipalign" -f 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

# Assinatura: local usa debug.keystore; Actions injeta a mesma chave
# pelos secrets, sem chave no repositório.
KEYSTORE_PATH="${ANDROID_KEYSTORE_PATH:-debug.keystore}"
KEYSTORE_PASSWORD="${ANDROID_KEYSTORE_PASSWORD:-android}"
KEY_ALIAS="${ANDROID_KEY_ALIAS:-androiddebugkey}"
KEY_PASSWORD="${ANDROID_KEY_PASSWORD:-android}"
if [ ! -f "$KEYSTORE_PATH" ]; then
  if [ -n "${ANDROID_KEYSTORE_PATH:-}" ]; then
    echo "Keystore dos secrets nao encontrada." >&2; exit 1
  fi
  keytool -genkeypair -keystore "$KEYSTORE_PATH" \
    -storepass "$KEYSTORE_PASSWORD" -keypass "$KEY_PASSWORD" -alias "$KEY_ALIAS" \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=BR" >/dev/null
fi
"$BT/apksigner" sign --ks "$KEYSTORE_PATH" --ks-key-alias "$KEY_ALIAS" \
  --ks-pass "pass:$KEYSTORE_PASSWORD" --key-pass "pass:$KEY_PASSWORD" \
  --out "$DIST/$APK_NAME" "$BUILD/aligned.apk"

echo "== Validando assinatura e conteudo =="
"$BT/apksigner" verify --verbose "$DIST/$APK_NAME"
"$BT/aapt2" dump badging "$DIST/$APK_NAME" | head -20
unzip -l "$DIST/$APK_NAME" | grep -E "assets/ddt/(DDT-Training_V42|UCH_transv)"
unzip -l "$DIST/$APK_NAME" | grep -E "assets/model3d/(index.html|sandero.glb)"
VERSION_NAME="$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' app/src/main/AndroidManifest.xml | head -1)"
UNIQUE_APK="sandero-scan-${VERSION_NAME}.apk"
cp "$DIST/$APK_NAME" "$DIST/$UNIQUE_APK"
mkdir -p ../your_files
cp "$DIST/$APK_NAME" "../your_files/$UNIQUE_APK"
ls -lh "$DIST/$APK_NAME" "$DIST/$UNIQUE_APK" "../your_files/$UNIQUE_APK"
sha256sum "$DIST/$APK_NAME" "$DIST/$UNIQUE_APK"
