# NOVA Player ships arm64-v8a only. PREFIX64 is set by native/build-native.sh.
APP_ABI :=
ifneq ($(PREFIX64),)
APP_ABI += arm64-v8a
endif

APP_PLATFORM := android-23
APP_STL := c++_shared
APP_SUPPORT_FLEXIBLE_PAGE_SIZES := true
