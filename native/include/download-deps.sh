#!/bin/bash -e
# Fetches the sources of every native dependency at a pinned version.
# Derived from mpv-android's buildscripts/include/download-deps.sh (MIT); see ../UPSTREAM_LICENSE_mpv-android.txt.
# Changes: git dependencies are pinned to a tag and verified against an expected commit, and cloned shallow.

. ./include/depinfo.sh

[ -z "$WGET" ] && WGET=wget

# clone_pinned <dir> <url> <tag> <expected-commit> [extra git-clone args]
clone_pinned () {
	local dir=$1 url=$2 tag=$3 commit=$4
	shift 4
	[ -d "$dir" ] && return 0
	git clone --quiet --depth 1 --branch "$tag" "$@" "$url" "$dir"
	local got
	got=$(git -C "$dir" rev-parse HEAD)
	if [ "$got" != "$commit" ]; then
		echo "ERROR: $dir tag $tag resolves to $got, expected $commit" >&2
		rm -rf "$dir"
		return 1
	fi
	echo "pinned $dir $tag $got"
}

mkdir -p deps && cd deps

# mbedtls
if [ ! -d mbedtls ]; then
	mkdir mbedtls
	$WGET https://github.com/Mbed-TLS/mbedtls/releases/download/mbedtls-$v_mbedtls/mbedtls-$v_mbedtls.tar.bz2 -O - | \
		tar -xj -C mbedtls --strip-components=1
fi

# dav1d
clone_pinned dav1d https://github.com/videolan/dav1d "$v_dav1d" "$c_dav1d"

# ffmpeg
clone_pinned ffmpeg https://github.com/FFmpeg/FFmpeg "$v_ffmpeg" "$c_ffmpeg"

# freetype2
[ ! -d freetype2 ] && git clone --recurse-submodules https://gitlab.freedesktop.org/freetype/freetype.git freetype2 -b VER-${v_freetype//./-}

# fribidi
if [ ! -d fribidi ]; then
	mkdir fribidi
	$WGET https://github.com/fribidi/fribidi/releases/download/v$v_fribidi/fribidi-$v_fribidi.tar.xz -O - | \
		tar -xJ -C fribidi --strip-components=1
fi

# harfbuzz
if [ ! -d harfbuzz ]; then
	mkdir harfbuzz
	$WGET https://github.com/harfbuzz/harfbuzz/releases/download/$v_harfbuzz/harfbuzz-$v_harfbuzz.tar.xz -O - | \
		tar -xJ -C harfbuzz --strip-components=1
fi

# unibreak
if [ ! -d unibreak ]; then
	mkdir unibreak
	$WGET https://github.com/adah1972/libunibreak/releases/download/libunibreak_${v_unibreak//./_}/libunibreak-${v_unibreak}.tar.gz -O - | \
		tar -xz -C unibreak --strip-components=1
fi

# libxml2
if [ ! -d libxml2 ]; then
	mkdir libxml2
	$WGET https://gitlab.gnome.org/GNOME/libxml2/-/archive/v${v_libxml2}/libxml2-v${v_libxml2}.tar.gz -O - | \
		tar -xz -C libxml2 --strip-components=1
fi

# fontconfig
if [ ! -d fontconfig ]; then
	mkdir fontconfig
	$WGET https://gitlab.freedesktop.org/fontconfig/fontconfig/-/archive/${v_fontconfig}/fontconfig-${v_fontconfig}.tar.gz -O - | \
		tar -xz -C fontconfig --strip-components=1
fi

# libass
clone_pinned libass https://github.com/libass/libass "$v_libass" "$c_libass"

# lua
if [ ! -d lua ]; then
	mkdir lua
	$WGET https://www.lua.org/ftp/lua-$v_lua.tar.gz -O - | \
		tar -xz -C lua --strip-components=1
fi

# libplacebo (submodules are fixed by the pinned superproject commit)
clone_pinned libplacebo https://github.com/haasn/libplacebo "$v_libplacebo" "$c_libplacebo" --recursive

# curl
if [ ! -d curl ]; then
	mkdir curl
	$WGET https://curl.se/download/curl-$v_curl.tar.gz -O - | \
		tar -xz -C curl --strip-components=1
fi

# mpv
clone_pinned mpv https://github.com/mpv-player/mpv "$v_mpv" "$c_mpv"

cd ..
