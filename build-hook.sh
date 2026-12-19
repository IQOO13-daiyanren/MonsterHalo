#!/usr/bin/env bash
# 编译对外版执行器。需要 aarch64 工具链（或把 CC 指向交叉编译器 / NDK clang）。
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CC="${CC:-gcc}"
SRC="$ROOT/src/halo_hook_pub.c"
SRC_PRIVATE="$ROOT/src/halo_hook17.c"
OUT="$ROOT/app/assets/halo_hook_pub"
# 实时动画公共引擎：两个源文件都会 #include "halo_anim.h"（同目录）。
if [ ! -f "$ROOT/src/halo_anim.h" ]; then
  echo "错误：缺少 src/halo_anim.h（实时动画公共引擎，两版执行器源码共用）" >&2
  exit 1
fi
VERFILE="$ROOT/app/assets/halo_hook_pub.version"
HASHFILE="$ROOT/src/halo_hook_pub.sha256"
TMP="${OUT}.tmp.$$"
VER_TMP="${VERFILE}.tmp.$$"
HASH_TMP="${HASHFILE}.tmp.$$"
trap 'rm -f "$TMP" "$VER_TMP" "$HASH_TMP"' EXIT

extract_version() {
  awk '$1 == "#define" && $2 == "HALO_VERSION" { v = $3; gsub(/"/, "", v); print v; exit }' "$1"
}

# 版本号以 C 源码的 HALO_VERSION 为准，每次构建同步生成版本文件。
VER="$(extract_version "$SRC")"
if [ -z "$VER" ]; then
  echo "错误：无法从 C 源码读取 HALO_VERSION" >&2; exit 1;
fi
if ! printf '%s' "$VER" | grep -Eq '^[0-9]+(\.[0-9]+)+$'; then
  echo "错误：HALO_VERSION 格式非法：'$VER'" >&2; exit 1;
fi
VER_PRIVATE="$(extract_version "$SRC_PRIVATE")"
if [ "$VER_PRIVATE" != "$VER" ]; then
  echo "错误：对外版与自用版 HALO_VERSION 不一致（$VER / ${VER_PRIVATE:-缺失}）" >&2; exit 1;
fi
echo "VERSION -> $VER"

command -v readelf >/dev/null 2>&1 || {
  echo "错误：缺少 readelf，无法校验 AArch64 / ELF 类型，拒绝构建" >&2; exit 1;
}

"$CC" -static-pie -O2 -s \
  -fstack-protector-strong -D_FORTIFY_SOURCE=2 \
  -Wall -Wextra -Wl,-z,relro,-z,now \
  -o "$TMP" "$SRC" -lpthread

# 防止在 x86 开发机上误把执行器资产换成 x86 ELF；换资产前先校验。
if ! readelf -h "$TMP" | grep -q 'Machine:.*AArch64'; then
  echo "错误：编译结果不是 AArch64 ELF。请用 aarch64-linux-gnu-gcc / NDK clang 交叉编译。" >&2
  exit 1
fi

# 防止误把自用版（com.monsterhalo）执行器打进对外 APK。
if ! grep -aq '/data/user/0/com.monsterhalo.pub/shared_prefs/halo.xml' "$TMP"; then
  echo "错误：执行器里找不到对外版包名路径，资产可能混版" >&2
  exit 1
fi
if grep -aq '/data/user/0/com.monsterhalo/shared_prefs/halo.xml' "$TMP"; then
  echo "错误：执行器里出现自用版包名路径，拒绝打包" >&2
  exit 1
fi

chmod 755 "$TMP"
mv -f "$TMP" "$OUT"
HASH="$(sha256sum "$OUT" | awk '{print $1}')"
printf '%s  app/assets/halo_hook_pub\n' "$HASH" > "$HASH_TMP"
mv -f "$HASH_TMP" "$HASHFILE"
printf '%s\n' "$VER" > "$VER_TMP"
chmod 644 "$VER_TMP"
mv -f "$VER_TMP" "$VERFILE"
echo "OK -> app/assets/halo_hook_pub"
echo "VERSION -> app/assets/halo_hook_pub.version ($VER)"
echo "SHA-256 -> $HASH"
ls -l "$OUT" "$VERFILE"
