#!/usr/bin/env bash
# Monster Halo 构建脚本
# 需要：JDK（javac/java）、Android SDK（platform 37 + build-tools 35）、zip
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP="$ROOT/app"
OUT="$ROOT/out-pub"
VERSION_CODE="${VERSION_CODE:-342}"
VERSION_NAME="${VERSION_NAME:-28.0.2}"
EXPECTED_CERT="${EXPECTED_CERT_SHA256:-DE:B3:09:4B:79:77:8A:51:24:31:89:C7:9C:D2:13:18:7B:9E:3E:7E:AE:15:74:11:46:87:78:02:03:3E:B0:5F}"
HOOK_HASH_FILE="${HOOK_HASH_FILE:-$ROOT/src/halo_hook_pub.sha256}"
HOOK_VERSION_FILE="$APP/assets/halo_hook_pub.version"

case "$VERSION_CODE" in ''|*[!0-9]*) echo "错误：VERSION_CODE 必须是数字"; exit 1;; esac
[ -n "$VERSION_NAME" ] || { echo "错误：VERSION_NAME 不能为空"; exit 1; }

: "${ANDROID_HOME:=${ANDROID_SDK_ROOT:-}}"
if [ -z "${ANDROID_HOME:-}" ] && [ -z "${BT_DIR:-}" ]; then
  echo "错误：请先 export ANDROID_HOME 指向你的 Android SDK 目录（或单独设置 BT_DIR / ANDROID_JAR）"; exit 1
fi

BT="${BT_DIR:-$ANDROID_HOME/build-tools/35.0.0}"
if [ -z "${ANDROID_JAR:-}" ]; then
  if [ -f "$ANDROID_HOME/platforms/android-37.0/android.jar" ]; then
    ANDROID_JAR="$ANDROID_HOME/platforms/android-37.0/android.jar"
  else
    ANDROID_JAR="$ANDROID_HOME/platforms/android-37/android.jar"
  fi
fi
if [ -z "${D8_JAR:-}" ]; then
  if [ -f "$ANDROID_HOME/build-tools/35.0.0/lib/d8.jar" ]; then
    D8_JAR="$ANDROID_HOME/build-tools/35.0.0/lib/d8.jar"
  else
    D8_JAR="$BT/lib/d8.jar"
  fi
fi
if [ -z "${APKSIGNER_JAR:-}" ]; then
  if [ -f "$ANDROID_HOME/build-tools/35.0.0/lib/apksigner.jar" ]; then
    APKSIGNER_JAR="$ANDROID_HOME/build-tools/35.0.0/lib/apksigner.jar"
  else
    APKSIGNER_JAR="$BT/lib/apksigner.jar"
  fi
fi
KS="${KS:-$ROOT/keystore.jks}"
: "${KS_PASS:?错误：请 export KS_PASS=<keystore 密码>}"
export KS_PASS
KEY_ALIAS="${KEY_ALIAS:-halo}"
KEY_PASS="${KEY_PASS:-$KS_PASS}"
export KEY_PASS
if [ -z "${SOURCE_DATE_EPOCH:-}" ]; then
  SOURCE_DATE_EPOCH="$(git -C "$ROOT" log -1 --format=%ct 2>/dev/null || date +%s)"
fi
export SOURCE_DATE_EPOCH
export TZ=UTC

command -v readelf >/dev/null 2>&1 || { echo "错误：缺少 readelf，拒绝无校验构建"; exit 1; }
command -v sha256sum >/dev/null 2>&1 || { echo "错误：缺少 sha256sum"; exit 1; }
[ -x "$BT/aapt2" ] || { echo "找不到 aapt2：$BT/aapt2"; exit 1; }
[ -x "$BT/zipalign" ] || { echo "找不到 zipalign：$BT/zipalign"; exit 1; }
[ -f "$APKSIGNER_JAR" ] || { echo "找不到 apksigner.jar：$APKSIGNER_JAR"; exit 1; }
[ -f "$ANDROID_JAR" ] || { echo "找不到 android.jar：$ANDROID_JAR"; exit 1; }
[ -f "$D8_JAR" ] || { echo "找不到 d8.jar：$D8_JAR（必须 build-tools 35）"; exit 1; }
JAVAC_VERSION="$(javac -version 2>&1)"
JAVAC_MAJOR="$(printf '%s\n' "$JAVAC_VERSION" | awk '{print $2}' | cut -d. -f1)"
case "$JAVAC_MAJOR" in ''|*[!0-9]*) echo "错误：无法识别 javac 版本：$JAVAC_VERSION"; exit 1;; esac
if [ "$JAVAC_MAJOR" -lt 17 ] || [ "$JAVAC_MAJOR" -gt 21 ]; then
  echo "错误：当前 $JAVAC_VERSION；请使用 JDK 17 或 21（build-tools 35 的 D8 在 JDK 25 上会崩溃）"; exit 1
fi
D8_VERSION_OUT="$(java -cp "$D8_JAR" com.android.tools.r8.D8 --version 2>&1 | head -1)"
case "$D8_VERSION_OUT" in
  D8\ 8.6.*) ;;
  *) echo "错误：$D8_VERSION_OUT；必须使用 Android SDK build-tools 35 的 D8 8.6.x"; exit 1 ;;
esac
if [ ! -f "$KS" ]; then
  echo "找不到 keystore：$KS"
  echo "可以用 keytool 生成一个："
  echo "  keytool -genkey -v -keystore keystore.jks -alias halo -keyalg RSA -keysize 2048 -validity 10000"
  exit 1
fi

if [ ! -s "$APP/assets/halo_hook_pub" ]; then
  echo "错误：缺少 app/assets/halo_hook_pub（先运行 ./build-hook.sh）"; exit 1
fi
if ! readelf -h "$APP/assets/halo_hook_pub" | grep -q 'Machine:.*AArch64'; then
  echo "错误：app/assets/halo_hook_pub 不是 AArch64，不能打进 APK"; exit 1
fi
if ! readelf -h "$APP/assets/halo_hook_pub" | grep -q 'Type:.*DYN'; then
  echo "错误：app/assets/halo_hook_pub 不是 PIE (DYN)"; exit 1
fi
if readelf -l "$APP/assets/halo_hook_pub" | grep -q 'INTERP'; then
  echo "错误：app/assets/halo_hook_pub 不是静态链接"; exit 1
fi
if readelf -d "$APP/assets/halo_hook_pub" 2>/dev/null | grep -q 'NEEDED'; then
  echo "错误：app/assets/halo_hook_pub 依赖动态库"; exit 1
fi
if ! grep -aq '/data/user/0/com.monsterhalo.pub/shared_prefs/halo.xml' "$APP/assets/halo_hook_pub"; then
  echo "错误：执行器缺少当前包名路径，资产可能混版"; exit 1
fi
if grep -aq '/data/user/0/com.monsterhalo/shared_prefs/halo.xml' "$APP/assets/halo_hook_pub"; then
  echo "错误：执行器包含旧包名路径，拒绝打包"; exit 1
fi
if [ ! -s "$HOOK_HASH_FILE" ]; then
  echo "错误：缺少执行器哈希清单 $HOOK_HASH_FILE；先运行 ./build-hook.sh"; exit 1
fi
EXPECTED_HOOK_HASH="$(awk 'NF {print $1; exit}' "$HOOK_HASH_FILE")"
ACTUAL_HOOK_HASH="$(sha256sum "$APP/assets/halo_hook_pub" | awk '{print $1}')"
if [ "$EXPECTED_HOOK_HASH" != "$ACTUAL_HOOK_HASH" ]; then
  echo "错误：执行器与 $HOOK_HASH_FILE 不一致（可能资产被替换或未重新构建）"
  echo "  expected=$EXPECTED_HOOK_HASH"
  echo "  actual  =$ACTUAL_HOOK_HASH"
  exit 1
fi
if [ ! -s "$HOOK_VERSION_FILE" ]; then
  echo "错误：缺少 $HOOK_VERSION_FILE；先运行 ./build-hook.sh"
  exit 1
fi
SRC_HOOK_VERSION="$(sed -nE 's/^[[:space:]]*#define[[:space:]]+HALO_VERSION[[:space:]]+"([^"]+)".*/\1/p' "$ROOT/src/halo_hook_pub.c" | head -n 1)"
ASSET_HOOK_VERSION="$(tr -d '[:space:]' < "$HOOK_VERSION_FILE")"
if [ -z "$SRC_HOOK_VERSION" ] || [ "$SRC_HOOK_VERSION" != "$ASSET_HOOK_VERSION" ]; then
  echo "错误：执行器版本文件与源码 HALO_VERSION 不一致"
  echo "  source=$SRC_HOOK_VERSION"
  echo "  asset =$ASSET_HOOK_VERSION"
  exit 1
fi
SRC_HOOK_HASH="$(sha256sum "$ROOT/src/halo_hook_pub.c" | awk '{print $1}')"
if ! grep -aq "MonsterHalo-Hook-$ASSET_HOOK_VERSION-src-$SRC_HOOK_HASH" "$APP/assets/halo_hook_pub"; then
  echo "错误：执行器内源码版本/源码哈希标记与当前源码不一致（请重新运行 ./build-hook.sh）"
  exit 1
fi

rm -rf "$OUT"; mkdir -p "$OUT/compiled" "$OUT/classes" "$OUT/dex" "$OUT/gen"

echo "[1/7] 资源编译"
"$BT/aapt2" compile --dir "$APP/res" -o "$OUT/compiled/"

echo "[2/7] 资源链接"
"$BT/aapt2" link \
  -o "$OUT/base.apk" \
  -I "$ANDROID_JAR" \
  -A "$APP/assets" \
  --manifest "$APP/AndroidManifest.xml" \
  --java "$OUT/gen" \
  --min-sdk-version 26 \
  --target-sdk-version 37 \
  --version-code "$VERSION_CODE" \
  --version-name "$VERSION_NAME" \
  $(find "$OUT/compiled" -name '*.flat' | sort)

echo "[3/7] javac"
javac -encoding UTF-8 -source 8 -target 8 -nowarn \
  -bootclasspath "$ANDROID_JAR:$BT/core-lambda-stubs.jar" \
  -d "$OUT/classes" \
  $(find "$APP/java" "$OUT/gen" -name '*.java')

echo "[4/7] d8"
java -cp "$D8_JAR" com.android.tools.r8.D8 \
  --lib "$ANDROID_JAR" --min-api 26 \
  --output "$OUT/dex" \
  $(find "$OUT/classes" -name '*.class')

echo "[5/7] 组装"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
touch -d "@$SOURCE_DATE_EPOCH" "$OUT/dex/classes.dex"
( cd "$OUT/dex" && zip -q -X "$OUT/unsigned.apk" classes.dex )

echo "[6/7] 对齐"
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

echo "[7/7] 签名"
SIGNED="$OUT/HaloControlPub.apk"
SIGN_ARGS=(--ks "$KS" --ks-pass "env:KS_PASS" --key-pass "env:KEY_PASS" \
  --ks-key-alias "$KEY_ALIAS" \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out "$SIGNED")
SIGN_ARGS+=("$OUT/aligned.apk")
java -jar "$APKSIGNER_JAR" sign "${SIGN_ARGS[@]}" </dev/null

echo "[verify] 签名/证书/包内容"
VERIFY_OUT="$OUT/verify.txt"
java -jar "$APKSIGNER_JAR" verify --verbose --print-certs "$SIGNED" > "$VERIFY_OUT"
grep -q '^Verified using v2 scheme (APK Signature Scheme v2): true$' "$VERIFY_OUT" || {
  echo "错误：APK v2 签名未验证通过"; exit 1;
}
grep -q '^Verified using v3 scheme (APK Signature Scheme v3): true$' "$VERIFY_OUT" || {
  echo "错误：APK v3 签名未验证通过"; exit 1;
}
SIGNERS="$(sed -n 's/^Number of signers: //p' "$VERIFY_OUT" | head -1)"
[ "$SIGNERS" = "1" ] || { echo "错误：签名者数量不是 1（$SIGNERS）"; exit 1; }
CERT_ACTUAL="$(grep -E 'certificate SHA-256 digest:' "$VERIFY_OUT" | head -1 | sed -E 's/.*certificate SHA-256 digest: *//' | tr -d '[:space:]:' | tr 'A-F' 'a-f')"
CERT_EXPECTED="$(printf '%s' "$EXPECTED_CERT" | tr -d ' :' | tr 'A-F' 'a-f')"
if [ "${#CERT_EXPECTED}" -ne 64 ] || printf '%s' "$CERT_EXPECTED" | grep -q '[^0-9a-f]'; then
  echo "错误：EXPECTED_CERT_SHA256 不是合法 SHA-256"; exit 1;
fi
if [ "$CERT_ACTUAL" != "$CERT_EXPECTED" ]; then
  echo "错误：APK 证书指纹不匹配"
  echo "  expected=$CERT_EXPECTED"
  echo "  actual  =$CERT_ACTUAL"
  exit 1
fi
echo "cert SHA-256 OK: $CERT_ACTUAL"

"$BT/zipalign" -c -p 4 "$SIGNED" >/dev/null
EMBEDDED_HASH="$(python3 -c 'import hashlib,sys,zipfile; print(hashlib.sha256(zipfile.ZipFile(sys.argv[1]).read("assets/halo_hook_pub")).hexdigest())' "$SIGNED")"
if [ "$EMBEDDED_HASH" != "$ACTUAL_HOOK_HASH" ]; then
  echo "错误：APK 内执行器哈希与已校验资产不一致"; exit 1
fi
if ! "$BT/aapt2" dump badging "$SIGNED" | grep -q "^package: name='com.monsterhalo.pub' versionCode='$VERSION_CODE' versionName='$VERSION_NAME'"; then
  echo "错误：APK 包名/版本号与构建参数不一致"; exit 1
fi

APK_HASH="$(sha256sum "$SIGNED" | awk '{print $1}')"
{
  echo "package=com.monsterhalo.pub"
  echo "version_code=$VERSION_CODE"
  echo "version_name=$VERSION_NAME"
  echo "source_date_epoch=$SOURCE_DATE_EPOCH"
  echo "built_utc=$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  echo "jdk=$(java -version 2>&1 | head -1)"
  echo "javac=$(javac -version 2>&1 | head -1)"
  echo "d8_jar_sha256=$(sha256sum "$D8_JAR" | awk '{print $1}')"
  echo "apksigner_jar_sha256=$(sha256sum "$APKSIGNER_JAR" | awk '{print $1}')"
  echo "android_jar_sha256=$(sha256sum "$ANDROID_JAR" | awk '{print $1}')"
  echo "executor_sha256=$ACTUAL_HOOK_HASH"
  echo "executor_source_sha256=$SRC_HOOK_HASH"
  echo "hook_version=$ASSET_HOOK_VERSION"
  echo "cert_sha256=$CERT_ACTUAL"
  echo "key_alias=$KEY_ALIAS"
  echo "apk_sha256=$APK_HASH"
} > "$OUT/build-info.txt"

chmod 644 "$SIGNED"
mv -f "$SIGNED" "$ROOT/HaloControlPub.apk"
echo "OK -> $ROOT/HaloControlPub.apk"
echo "APK SHA-256: $APK_HASH"
echo "构建信息: $OUT/build-info.txt"
ls -l "$ROOT/HaloControlPub.apk"

# 发布物校验和与 APK/内嵌执行器保持同一构建快照，避免 README/SHA 落后。
SHA_TMP="$ROOT/SHA256SUMS.tmp.$$"
printf '%s  app/assets/halo_hook_pub\n%s  HaloControlPub.apk\n' \
  "$ACTUAL_HOOK_HASH" "$APK_HASH" > "$SHA_TMP"
chmod 644 "$SHA_TMP"
mv -f "$SHA_TMP" "$ROOT/SHA256SUMS"
