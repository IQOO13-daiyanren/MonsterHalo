#!/usr/bin/env bash
# 编译执行器。需要 aarch64 工具链（或把 CC 指向交叉编译器 / NDK clang）。
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CC="${CC:-gcc}"
SRC="$ROOT/src/halo_hook_pub.c"
OUT="$ROOT/app/assets/halo_hook_pub"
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
echo "VERSION -> $VER"
SRC_HASH="$(sha256sum "$SRC" | awk '{print $1}')"
echo "SOURCE SHA-256 -> $SRC_HASH"

command -v readelf >/dev/null 2>&1 || {
  echo "错误：缺少 readelf，无法校验 AArch64 / ELF 类型，拒绝构建" >&2; exit 1;
}

"$CC" -static-pie -O2 -s \
  -fstack-protector-strong -D_FORTIFY_SOURCE=2 \
  -DHALO_SOURCE_SHA="\"$SRC_HASH\"" \
  -Wall -Wextra -Wl,-z,relro,-z,now \
  -o "$TMP" "$SRC" -lpthread

# 防止在 x86 开发机上误把执行器资产换成 x86 ELF；换资产前先校验。
if ! readelf -h "$TMP" | grep -q 'Machine:.*AArch64'; then
  echo "错误：编译结果不是 AArch64 ELF。请用 aarch64-linux-gnu-gcc / NDK clang 交叉编译。" >&2
  exit 1
fi
if ! readelf -h "$TMP" | grep -q 'Type:.*DYN'; then
  echo "错误：执行器不是 PIE (DYN) 可执行文件" >&2
  exit 1
fi
if readelf -l "$TMP" | grep -q 'INTERP'; then
  echo "错误：执行器不是静态链接（存在 PT_INTERP）" >&2
  exit 1
fi
if readelf -d "$TMP" 2>/dev/null | grep -q 'NEEDED'; then
  echo "错误：执行器依赖动态库（NEEDED）" >&2
  exit 1
fi
if ! grep -aq "MonsterHalo-Hook-$VER-src-$SRC_HASH" "$TMP"; then
  echo "错误：执行器内未找到源码版本/源码哈希标记" >&2
  exit 1
fi

# 防止执行器资产带入旧包名路径。
if ! grep -aq '/data/user/0/com.monsterhalo.pub/shared_prefs/halo.xml' "$TMP"; then
  echo "错误：执行器里找不到当前包名路径，资产可能混版" >&2
  exit 1
fi
if grep -aq '/data/user/0/com.monsterhalo/shared_prefs/halo.xml' "$TMP"; then
  echo "错误：执行器里出现旧包名路径，拒绝打包" >&2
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
