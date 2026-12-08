#pragma once

#include <android/log.h>

#define DEBUG 1

#define LOG_TAG "NovaMpv"
#define ALOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#if DEBUG
#define ALOGV(...) __android_log_print(ANDROID_LOG_VERBOSE, LOG_TAG, __VA_ARGS__)
#else
#define ALOGV(...) (void)0
#endif

// Only for conditions the process cannot recover from (no JavaVM, thread creation failure).
// Misuse of the API (calling before create(), bad arguments) returns an error code instead.
__attribute__((noreturn)) void die(const char *msg);

// Returns `ret` from the enclosing JNI function when libmpv has not been created.
#define CHECK_MPV_INIT_OR(ret) do { \
        if (__builtin_expect(!g_mpv, 0)) { \
            ALOGE("%s: libmpv is not created", __func__); \
            return ret; \
        } \
    } while (0)
