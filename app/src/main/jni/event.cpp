// Derived from mpv-android (MIT) app/src/main/jni/event.cpp; see NOTICE.md.
#include <jni.h>

#include <mpv/client.h>

#include "globals.h"
#include "jni_utils.h"
#include "log.h"

static void sendPropertyUpdateToJava(JNIEnv *env, mpv_event_property *prop)
{
    jstring jprop = utf8_to_jstring(env, prop->name);
    jstring jvalue = NULL;
    switch (prop->format) {
    case MPV_FORMAT_NONE:
        env->CallStaticVoidMethod(mpv_MpvLib, mpv_MpvLib_eventProperty_S, jprop);
        break;
    case MPV_FORMAT_FLAG:
        env->CallStaticVoidMethod(mpv_MpvLib, mpv_MpvLib_eventProperty_Sb, jprop,
            (jboolean) (*(int*)prop->data != 0));
        break;
    case MPV_FORMAT_INT64:
        env->CallStaticVoidMethod(mpv_MpvLib, mpv_MpvLib_eventProperty_Sl, jprop,
            (jlong) *(int64_t*)prop->data);
        break;
    case MPV_FORMAT_DOUBLE:
        env->CallStaticVoidMethod(mpv_MpvLib, mpv_MpvLib_eventProperty_Sd, jprop,
            (jdouble) *(double*)prop->data);
        break;
    case MPV_FORMAT_STRING:
        jvalue = utf8_to_jstring(env, *(const char**)prop->data);
        env->CallStaticVoidMethod(mpv_MpvLib, mpv_MpvLib_eventProperty_SS, jprop, jvalue);
        break;
    default:
        ALOGV("sendPropertyUpdateToJava: Unknown property update format received in callback: %d!", prop->format);
        break;
    }
    clear_pending_exception(env, "eventProperty");
    if (jprop)
        env->DeleteLocalRef(jprop);
    if (jvalue)
        env->DeleteLocalRef(jvalue);
}

static void sendEventToJava(JNIEnv *env, int event)
{
    env->CallStaticVoidMethod(mpv_MpvLib, mpv_MpvLib_event, event);
    clear_pending_exception(env, "event");
}

// mpv_event_end_file::error is available since client API 1.9 (see include/mpv/client.h).
static void sendEndFileToJava(JNIEnv *env, mpv_event_end_file *ef)
{
    env->CallStaticVoidMethod(mpv_MpvLib, mpv_MpvLib_eventEndFile, (jint) ef->reason, (jint) ef->error);
    clear_pending_exception(env, "eventEndFile");
}

static void sendLogMessageToJava(JNIEnv *env, mpv_event_log_message *msg)
{
    jstring jprefix = utf8_to_jstring(env, msg->prefix);
    jstring jtext = utf8_to_jstring(env, msg->text);

    env->CallStaticVoidMethod(mpv_MpvLib, mpv_MpvLib_logMessage_SiS,
        jprefix, (jint) msg->log_level, jtext);
    clear_pending_exception(env, "logMessage");

    if (jprefix)
        env->DeleteLocalRef(jprefix);
    if (jtext)
        env->DeleteLocalRef(jtext);
}

void *event_thread(void *arg)
{
    JNIEnv *env = NULL;
    acquire_jni_env(g_vm, &env);
    if (!env)
        die("failed to acquire java env");

    mpv_handle *mpv = g_mpv;
    while (1) {
        mpv_event *mp_event;
        mpv_event_property *mp_property = NULL;
        mpv_event_log_message *msg = NULL;

        mp_event = mpv_wait_event(mpv, -1.0);

        if (g_event_thread_request_exit)
            break;

        if (mp_event->event_id == MPV_EVENT_NONE)
            continue;

        switch (mp_event->event_id) {
        case MPV_EVENT_LOG_MESSAGE:
            msg = (mpv_event_log_message*)mp_event->data;
            ALOGV("[%s:%s] %s", msg->prefix, msg->level, msg->text);
            sendLogMessageToJava(env, msg);
            break;
        case MPV_EVENT_PROPERTY_CHANGE:
            mp_property = (mpv_event_property*)mp_event->data;
            sendPropertyUpdateToJava(env, mp_property);
            break;
        case MPV_EVENT_END_FILE:
            sendEndFileToJava(env, (mpv_event_end_file*)mp_event->data);
            break;
        default:
            ALOGV("event: %s\n", mpv_event_name(mp_event->event_id));
            sendEventToJava(env, mp_event->event_id);
            break;
        }
    }

    g_vm->DetachCurrentThread();

    return NULL;
}
