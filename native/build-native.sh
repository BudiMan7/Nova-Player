#!/bin/bash -e
# shellcheck disable=SC2154  # v_* variables come from include/depinfo.sh
# NOVA Player native build driver (arm64-v8a only).
#
# Stages (run in this order; `all` runs every stage):
#   sdk    link/download the Android SDK + NDK pinned in include/depinfo.sh
#   deps   download pinned sources and build FFmpeg, libass, libplacebo, lua, curl, ... into prefix/arm64
#   mpv    build libmpv.so against that prefix
#   jni    build libplayer.so (the NOVA JNI bridge) and stage every .so into app/src/main/jniLibs/arm64-v8a
#
# Based on mpv-android's buildscripts/include/ci.sh (MIT, see UPSTREAM_LICENSE_mpv-android.txt).

cd "$( dirname "${BASH_SOURCE[0]}" )"
HERE=$PWD
ROOT=$(cd .. && pwd)
# shellcheck source=native/include/depinfo.sh disable=SC1091,SC2154
. ./include/depinfo.sh

ARCH=arm64
ABI=arm64-v8a
JNILIBS="$ROOT/app/src/main/jniLibs/$ABI"

msg() { printf '==> %s\n' "$1"; }

stage_sdk() {
	export WGET="wget --progress=dot:giga"
	if [[ -n "$ANDROID_HOME" && -d "$ANDROID_HOME" && ! -e sdk/android-sdk-linux ]]; then
		msg "Linking existing SDK ($ANDROID_HOME)"
		mkdir -p sdk
		ln -sv "$ANDROID_HOME" sdk/android-sdk-linux
	fi
	msg "Fetching SDK + NDK ($v_ndk / $v_ndk_n)"
	IN_CI=1 ./include/download-sdk.sh
}

stage_deps() {
	export WGET="wget --progress=dot:giga"
	msg "Fetching pinned dependency sources"
	./include/download-deps.sh
	msg "Compiling dependencies ($ARCH)"
	./buildall.sh --only-deps mpv --arch "$ARCH"
}

stage_mpv() {
	msg "Building libmpv ($v_mpv, $ARCH)"
	if [[ ! -d deps/mpv ]]; then
		# prefix came from the cache: only the mpv sources are missing
		WGET="wget --progress=dot:giga" ./include/download-deps.sh
	fi
	./buildall.sh -n mpv --arch "$ARCH" || {
		build_dir="deps/mpv/_build_$ARCH"
		[ -f "$build_dir/config.h" ] || cat "$build_dir/meson-logs/meson-log.txt" 2>/dev/null || true
		exit 1
	}
}

stage_jni() {
	. ./include/path.sh   # sets $cores
	local ndk="$HERE/sdk/android-ndk-${v_ndk}"
	local prefix="$HERE/prefix/$ARCH"
	[ -f "$prefix/lib/libmpv.so" ] || { echo "ERROR: $prefix/lib/libmpv.so missing - run the mpv stage first" >&2; exit 1; }
	[ -x "$ndk/ndk-build" ] || { echo "ERROR: $ndk/ndk-build missing - run the sdk stage first" >&2; exit 1; }

	msg "Building libplayer.so"
	mkdir -p "$JNILIBS"
	PREFIX64="$prefix" "$ndk/ndk-build" -C "$ROOT/app/src/main" -j"${cores:-4}" \
		NDK_LIBS_OUT="$ROOT/app/src/main/jniLibs" NDK_OUT="$ROOT/app/build/ndk-obj"

	# ndk-build only installs prebuilt libraries it considers reachable from libplayer.
	# libmpv loads the FFmpeg libraries at run time, so make sure every one of them is staged.
	for lib in libmpv libavcodec libavformat libavutil libavfilter libavdevice libswresample libswscale libpostproc; do
		if [ -f "$prefix/lib/$lib.so" ] && [ ! -f "$JNILIBS/$lib.so" ]; then
			echo "staging $lib.so (not installed by ndk-build)"
			cp "$prefix/lib/$lib.so" "$JNILIBS/"
		fi
	done

	msg "Staged native libraries:"
	ls -l "$JNILIBS"
	python3 -I "$ROOT/tools/verify_native_layout.py" "$JNILIBS"
}

case "${1:-all}" in
	sdk)  stage_sdk ;;
	deps) stage_deps ;;
	mpv)  stage_mpv ;;
	jni)  stage_jni ;;
	all)  stage_sdk; stage_deps; stage_mpv; stage_jni ;;
	*)    echo "usage: $0 [sdk|deps|mpv|jni|all]" >&2; exit 1 ;;
esac
