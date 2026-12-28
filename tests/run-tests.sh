#!/usr/bin/env bash
# 本地/CI 可运行的最小回归测试，不需要 Android SDK 或真机。
# C 部分验证执行器 SharedPreferences 解析；Java 部分验证 App 抽取出的纯逻辑（JDK 17+）。
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CC="${CC:-cc}"
BIN="${TMPDIR:-/tmp}/halo-prefs-test.$$"
JAVA_OUT="${TMPDIR:-/tmp}/halo-java-test.$$"
trap 'rm -f "$BIN"; rm -rf "$JAVA_OUT"' EXIT

"$CC" -O0 -Wall -Wextra -Werror -pthread -I"$ROOT" \
  "$ROOT/tests/test_prefs.c" -o "$BIN"
timeout 15 "$BIN"

# GNU ld 包装文件、时钟和设备操作；只执行离线模拟入口。
"$CC" -O0 -Wall -Wextra -Werror -pthread -I"$ROOT" \
  -Wl,--wrap=clock_gettime,--wrap=usleep,--wrap=stat,--wrap=open,--wrap=fstat,--wrap=read,--wrap=write,--wrap=fsync,--wrap=unlink,--wrap=close,--wrap=ioctl \
  "$ROOT/tests/test_runtime.c" -o "$BIN"
timeout 15 "$BIN"

# Java 纯逻辑测试：优先 JAVA_HOME（CI 用 setup-java 17），否则用 PATH 里的 JDK 17+。
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ] && [ -x "$JAVA_HOME/bin/java" ]; then
  JAVAC="$JAVA_HOME/bin/javac"
  JAVA="$JAVA_HOME/bin/java"
elif command -v javac >/dev/null 2>&1 && command -v java >/dev/null 2>&1; then
  JAVAC="$(command -v javac)"
  JAVA="$(command -v java)"
else
  echo "错误：找不到 javac/java；请安装 JDK 17 或更高版本（或设置 JAVA_HOME）" >&2
  exit 1
fi

mkdir -p "$JAVA_OUT"
"$JAVAC" -encoding UTF-8 --release 8 -Xlint:-options -d "$JAVA_OUT" \
  "$ROOT/app/java/com/monsterhalo/Lang.java" \
  "$ROOT/app/java/com/monsterhalo/Stage.java" \
  "$ROOT/app/java/com/monsterhalo/StageCodec.java" \
  "$ROOT/app/java/com/monsterhalo/ChargeEffect.java" \
  "$ROOT/app/java/com/monsterhalo/ChargeRule.java" \
  "$ROOT/app/java/com/monsterhalo/HaloStatus.java" \
  "$ROOT/app/java/com/monsterhalo/HealthReport.java" \
  "$ROOT/app/java/com/monsterhalo/UltraCodec.java" \
  "$ROOT/app/java/com/monsterhalo/BinderEffect.java" \
  "$ROOT/app/java/com/monsterhalo/BinderPolicy.java" \
  "$ROOT/app/java/com/monsterhalo/BinderStopPolicy.java" \
  "$ROOT/app/java/com/monsterhalo/BinderPresets.java" \
  "$ROOT/app/java/com/monsterhalo/BinderCustom.java" \
  "$ROOT/tests/HaloLogicTest.java" \
  "$ROOT/tests/BinderLogicTest.java"
timeout 15 "$JAVA" -cp "$JAVA_OUT" com.monsterhalo.HaloLogicTest
timeout 15 "$JAVA" -cp "$JAVA_OUT" com.monsterhalo.BinderLogicTest
