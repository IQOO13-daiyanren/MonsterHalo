#!/usr/bin/env bash
# 本地/CI 可运行的最小回归测试，不需要 Android SDK 或真机。
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CC="${CC:-cc}"
BIN="${TMPDIR:-/tmp}/halo-prefs-test.$$"
trap 'rm -f "$BIN"' EXIT

"$CC" -O0 -Wall -Wextra -Werror -pthread -I"$ROOT" \
  "$ROOT/tests/test_prefs.c" -o "$BIN"
timeout 15 "$BIN"
