#!/bin/bash -e
# Host-side checks for the native bridge that need no Android toolchain:
#   1. utf8.h unit test
#   2. syntax/type check of every JNI source against the real libmpv, FFmpeg and JNI headers
# Usage: tools/run_host_checks.sh <dir containing mpv/client.h, libavcodec/jni.h, android/log.h>
# (CI passes the headers of the freshly built prefix; android/log.h comes from the NDK there.)
INC=${1:?usage: run_host_checks.sh <include-dir>}
ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
JNI_SRC="$ROOT/app/src/main/jni"
JH=${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")}
CXX=${CXX:-clang++}
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT

$CXX -std=c++17 -Wall -Wextra -Werror -I"$JNI_SRC" "$ROOT/tools/native_tests/utf8_test.cpp" -o "$OUT/utf8_test"
"$OUT/utf8_test"

for f in main event property render jni_utils log; do
	$CXX -std=c++17 -Wall -Wextra -Wno-unused-parameter -fsyntax-only \
		-I"$JNI_SRC" -I"$INC" -I"$JH/include" -I"$JH/include/linux" "$JNI_SRC/$f.cpp"
	echo "syntax OK: $f.cpp"
done
