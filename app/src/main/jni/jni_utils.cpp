#define UTIL_EXTERN
#include "jni_utils.h"

#include <jni.h>
#include <stdlib.h>

#include "log.h"
#include "utf8.h"

bool acquire_jni_env(JavaVM *vm, JNIEnv **env)
{
    int ret = vm->GetEnv((void**) env, JNI_VERSION_1_6);
    if (ret == JNI_EDETACHED)
#ifdef __ANDROID__
        return vm->AttachCurrentThread(env, NULL) == 0;
#else
        // the JDK's jni.h (used only for host-side syntax checks) takes void** here
        return vm->AttachCurrentThread(reinterpret_cast<void **>(env), NULL) == 0;
#endif
    else
        return ret == JNI_OK;
}

std::string jstring_to_utf8(JNIEnv *env, jstring s)
{
    if (!s)
        return std::string();
    const jchar *chars = env->GetStringChars(s, NULL);
    if (!chars)
        return std::string();
    jsize len = env->GetStringLength(s);
    std::string out = nova::utf16_to_utf8(reinterpret_cast<const char16_t *>(chars), static_cast<size_t>(len));
    env->ReleaseStringChars(s, chars);
    return out;
}

jstring utf8_to_jstring(JNIEnv *env, const char *s)
{
    std::u16string u = nova::utf8_to_utf16(s ? s : "");
    return env->NewString(reinterpret_cast<const jchar *>(u.data()), static_cast<jsize>(u.size()));
}

void clear_pending_exception(JNIEnv *env, const char *where)
{
    if (env->ExceptionCheck()) {
        ALOGE("Java exception in %s", where);
        env->ExceptionDescribe();
        env->ExceptionClear();
    }
}

// Apparently it's considered slow to FindClass and GetMethodID every time we need them,
// so let's have a nice cache here.
bool init_methods_cache(JNIEnv *env)
{
    static bool methods_initialized = false;
    if (methods_initialized)
        return true;

    bool ok = true;
    auto find_class = [&](const char *name) -> jclass {
        jclass local = env->FindClass(name);
        if (!local) {
            ALOGE("FindClass(%s) failed", name);
            env->ExceptionClear();
            ok = false;
            return NULL;
        }
        jclass global = reinterpret_cast<jclass>(env->NewGlobalRef(local));
        env->DeleteLocalRef(local);
        return global;
    };
    auto method = [&](jclass cls, const char *name, const char *sig) -> jmethodID {
        if (!cls)
            return NULL;
        jmethodID id = env->GetMethodID(cls, name, sig);
        if (!id) {
            ALOGE("GetMethodID(%s %s) failed", name, sig);
            env->ExceptionClear();
            ok = false;
        }
        return id;
    };
    auto static_method = [&](jclass cls, const char *name, const char *sig) -> jmethodID {
        if (!cls)
            return NULL;
        jmethodID id = env->GetStaticMethodID(cls, name, sig);
        if (!id) {
            ALOGE("GetStaticMethodID(%s %s) failed", name, sig);
            env->ExceptionClear();
            ok = false;
        }
        return id;
    };

    java_Integer = find_class("java/lang/Integer");
    java_Integer_init = method(java_Integer, "<init>", "(I)V");
    java_Double = find_class("java/lang/Double");
    java_Double_init = method(java_Double, "<init>", "(D)V");
    java_Boolean = find_class("java/lang/Boolean");
    java_Boolean_init = method(java_Boolean, "<init>", "(Z)V");

    mpv_MpvLib = find_class(NOVA_JNI_CLASS);
    mpv_MpvLib_eventProperty_S  = static_method(mpv_MpvLib, "eventProperty", "(Ljava/lang/String;)V");
    mpv_MpvLib_eventProperty_Sb = static_method(mpv_MpvLib, "eventProperty", "(Ljava/lang/String;Z)V");
    mpv_MpvLib_eventProperty_Sl = static_method(mpv_MpvLib, "eventProperty", "(Ljava/lang/String;J)V");
    mpv_MpvLib_eventProperty_Sd = static_method(mpv_MpvLib, "eventProperty", "(Ljava/lang/String;D)V");
    mpv_MpvLib_eventProperty_SS = static_method(mpv_MpvLib, "eventProperty", "(Ljava/lang/String;Ljava/lang/String;)V");
    mpv_MpvLib_event            = static_method(mpv_MpvLib, "event", "(I)V");
    mpv_MpvLib_eventEndFile     = static_method(mpv_MpvLib, "eventEndFile", "(II)V");
    mpv_MpvLib_logMessage_SiS   = static_method(mpv_MpvLib, "logMessage", "(Ljava/lang/String;ILjava/lang/String;)V");

    methods_initialized = ok;
    return ok;
}
