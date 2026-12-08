// Derived from mpv-android (MIT) app/src/main/jni/render.cpp; see NOTICE.md.
//
// Rendering model (same as mpv-android): the Android Surface is handed to libmpv through the
// `wid` option as a JNI global reference; libmpv's `gpu-context=android` creates its own EGL
// context on it. Decoded frames never pass through Java.
#include <jni.h>

#include <mpv/client.h>

#include "jni_utils.h"
#include "log.h"
#include "globals.h"

extern "C" {
    jni_func(jint, attachSurface, jobject surface_);
    jni_func(jint, detachSurface);
};

static jobject surface;

jni_func(jint, attachSurface, jobject surface_) {
    CHECK_MPV_INIT_OR(NOVA_ERR_NOT_CREATED);
    if (!surface_)
        return NOVA_ERR_BAD_ARGUMENT;

    jobject new_ref = env->NewGlobalRef(surface_);
    if (!new_ref)
        return NOVA_ERR_ENVIRONMENT;
    int64_t wid = reinterpret_cast<intptr_t>(new_ref);
    int result = mpv_set_option(g_mpv, "wid", MPV_FORMAT_INT64, &wid);
    if (result < 0) {
        ALOGE("mpv_set_option(wid) returned error %s", mpv_error_string(result));
        env->DeleteGlobalRef(new_ref);
        return result;
    }
    if (surface)
        env->DeleteGlobalRef(surface);
    surface = new_ref;
    return 0;
}

jni_func(jint, detachSurface) {
    CHECK_MPV_INIT_OR(NOVA_ERR_NOT_CREATED);

    int64_t wid = 0;
    int result = mpv_set_option(g_mpv, "wid", MPV_FORMAT_INT64, &wid);
    if (result < 0)
        ALOGE("mpv_set_option(wid) returned error %s", mpv_error_string(result));

    if (surface) {
        env->DeleteGlobalRef(surface);
        surface = NULL;
    }
    return result;
}
