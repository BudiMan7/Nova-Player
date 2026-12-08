// Derived from mpv-android (MIT) app/src/main/jni/main.cpp; see NOTICE.md.
#include <jni.h>
#include <stdlib.h>
#include <stdio.h>
#include <time.h>
#include <locale.h>
#include <atomic>
#include <string>

#include <mpv/client.h>

#include <pthread.h>

extern "C" {
    #include <libavcodec/jni.h>
}

#include "globals.h"
#include "log.h"
#include "jni_utils.h"
#include "event.h"

#define ARRAYLEN(a) (sizeof(a)/sizeof(a[0]))

extern "C" {
    jni_func(jint, create, jobject appctx);
    jni_func(jint, init);
    jni_func(void, destroy);

    jni_func(jint, command, jobjectArray jarray);
    jni_func(jstring, errorString, jint code);
};

JavaVM *g_vm;
mpv_handle *g_mpv;
std::atomic<bool> g_event_thread_request_exit(false);

static pthread_t event_thread_id;
static bool event_thread_started = false;
static jobject global_appctx;

static bool prepare_environment(JNIEnv *env, jobject appctx) {
    setlocale(LC_NUMERIC, "C");

    g_vm = NULL;
    env->GetJavaVM(&g_vm);
    if (!g_vm) {
        ALOGE("failed to get jvm");
        return false;
    }
    av_jni_set_java_vm(g_vm, NULL);

    if (global_appctx)
        env->DeleteGlobalRef(global_appctx);
    global_appctx = env->NewGlobalRef(appctx);
    if (global_appctx)
        av_jni_set_android_app_ctx(global_appctx, NULL);

    return init_methods_cache(env);
}

jni_func(jint, create, jobject appctx) {
    if (g_mpv)
        return NOVA_ERR_ALREADY_CREATED;
    if (!appctx)
        return NOVA_ERR_BAD_ARGUMENT;

    if (!prepare_environment(env, appctx))
        return NOVA_ERR_ENVIRONMENT;

    g_mpv = mpv_create();
    if (!g_mpv) {
        ALOGE("mpv_create failed");
        return NOVA_ERR_ENVIRONMENT;
    }

    // use terminal log level but request verbose messages
    // this way --msg-level can be used to adjust later
    mpv_request_log_messages(g_mpv, "terminal-default");
    mpv_set_option_string(g_mpv, "msg-level", "all=v");
    return 0;
}

jni_func(jint, init) {
    CHECK_MPV_INIT_OR(NOVA_ERR_NOT_CREATED);

    int result = mpv_initialize(g_mpv);
    if (result < 0) {
        ALOGE("mpv_initialize failed: %s", mpv_error_string(result));
        return result;
    }

    g_event_thread_request_exit = false;
    if (pthread_create(&event_thread_id, NULL, event_thread, NULL) != 0)
        die("thread create failed");
    pthread_setname_np(event_thread_id, "nova_mpv_event");
    event_thread_started = true;
    return 0;
}

jni_func(void, destroy) {
    if (!g_mpv) {
        ALOGV("mpv destroy called but it's already destroyed");
        return;
    }

    if (event_thread_started) {
        // poke event thread and wait for it to exit
        g_event_thread_request_exit = true;
        mpv_wakeup(g_mpv);
        pthread_join(event_thread_id, NULL);
        event_thread_started = false;
    }

    mpv_terminate_destroy(g_mpv);
    g_mpv = NULL;
}

jni_func(jint, command, jobjectArray jarray) {
    CHECK_MPV_INIT_OR(NOVA_ERR_NOT_CREATED);
    if (!jarray)
        return NOVA_ERR_BAD_ARGUMENT;

    const jsize len = env->GetArrayLength(jarray);
    const char *arguments[64] = {0};
    if (len <= 0 || static_cast<size_t>(len) >= ARRAYLEN(arguments)) // null-terminated
        return NOVA_ERR_BAD_ARGUMENT;

    std::string storage[ARRAYLEN(arguments)];
    for (jsize i = 0; i < len; ++i) {
        jstring element = (jstring)env->GetObjectArrayElement(jarray, i);
        if (!element)
            return NOVA_ERR_BAD_ARGUMENT;
        storage[i] = jstring_to_utf8(env, element);
        env->DeleteLocalRef(element);
        arguments[i] = storage[i].c_str();
    }

    int result = mpv_command(g_mpv, arguments);
    if (result < 0)
        ALOGE("mpv_command(%s) returned error %s", arguments[0], mpv_error_string(result));
    return result;
}

jni_func(jstring, errorString, jint code) {
    return utf8_to_jstring(env, mpv_error_string(code));
}
