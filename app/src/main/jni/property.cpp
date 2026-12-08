// Derived from mpv-android (MIT) app/src/main/jni/property.cpp; see NOTICE.md.
#include <jni.h>
#include <stdlib.h>
#include <string>

#include <mpv/client.h>

#include "jni_utils.h"
#include "log.h"
#include "globals.h"

extern "C" {
    jni_func(jint, setOptionString, jstring option, jstring value);

    jni_func(jobject, getPropertyInt, jstring property);
    jni_func(jint, setPropertyInt, jstring property, jint value);
    jni_func(jobject, getPropertyDouble, jstring property);
    jni_func(jint, setPropertyDouble, jstring property, jdouble value);
    jni_func(jobject, getPropertyBoolean, jstring property);
    jni_func(jint, setPropertyBoolean, jstring property, jboolean value);
    jni_func(jstring, getPropertyString, jstring jproperty);
    jni_func(jint, setPropertyString, jstring jproperty, jstring jvalue);

    jni_func(jint, observeProperty, jstring property, jint format);
}

jni_func(jint, setOptionString, jstring joption, jstring jvalue) {
    CHECK_MPV_INIT_OR(NOVA_ERR_NOT_CREATED);
    if (!joption || !jvalue)
        return NOVA_ERR_BAD_ARGUMENT;

    std::string option = jstring_to_utf8(env, joption);
    std::string value = jstring_to_utf8(env, jvalue);

    int result = mpv_set_option_string(g_mpv, option.c_str(), value.c_str());
    if (result < 0)
        ALOGE("mpv_set_option_string(%s) returned error %s", option.c_str(), mpv_error_string(result));
    return result;
}

static int common_get_property(JNIEnv *env, jstring jproperty, mpv_format format, void *output)
{
    CHECK_MPV_INIT_OR(NOVA_ERR_NOT_CREATED);
    if (!jproperty)
        return NOVA_ERR_BAD_ARGUMENT;

    std::string prop = jstring_to_utf8(env, jproperty);
    int result = mpv_get_property(g_mpv, prop.c_str(), format, output);
    if (result == MPV_ERROR_PROPERTY_UNAVAILABLE)
        ALOGV("mpv_get_property(%s) format %d was unavailable", prop.c_str(), format);
    else if (result < 0)
        ALOGE("mpv_get_property(%s) format %d returned error %s", prop.c_str(), format, mpv_error_string(result));
    return result;
}

static int common_set_property(JNIEnv *env, jstring jproperty, mpv_format format, void *value)
{
    CHECK_MPV_INIT_OR(NOVA_ERR_NOT_CREATED);
    if (!jproperty)
        return NOVA_ERR_BAD_ARGUMENT;

    std::string prop = jstring_to_utf8(env, jproperty);
    int result = mpv_set_property(g_mpv, prop.c_str(), format, value);
    if (result < 0)
        ALOGE("mpv_set_property(%s) format %d returned error %s", prop.c_str(), format, mpv_error_string(result));
    return result;
}

jni_func(jobject, getPropertyInt, jstring jproperty) {
    int64_t value = 0;
    if (common_get_property(env, jproperty, MPV_FORMAT_INT64, &value) < 0)
        return NULL;
    return env->NewObject(java_Integer, java_Integer_init, (jint)value);
}

jni_func(jobject, getPropertyDouble, jstring jproperty) {
    double value = 0;
    if (common_get_property(env, jproperty, MPV_FORMAT_DOUBLE, &value) < 0)
        return NULL;
    return env->NewObject(java_Double, java_Double_init, (jdouble)value);
}

jni_func(jobject, getPropertyBoolean, jstring jproperty) {
    int value = 0;
    if (common_get_property(env, jproperty, MPV_FORMAT_FLAG, &value) < 0)
        return NULL;
    return env->NewObject(java_Boolean, java_Boolean_init, (jboolean)value);
}

jni_func(jstring, getPropertyString, jstring jproperty) {
    char *value = NULL;
    if (common_get_property(env, jproperty, MPV_FORMAT_STRING, &value) < 0 || !value)
        return NULL;
    jstring jvalue = utf8_to_jstring(env, value);
    mpv_free(value);
    return jvalue;
}

jni_func(jint, setPropertyInt, jstring jproperty, jint jvalue) {
    int64_t value = static_cast<int64_t>(jvalue);
    return common_set_property(env, jproperty, MPV_FORMAT_INT64, &value);
}

jni_func(jint, setPropertyDouble, jstring jproperty, jdouble jvalue) {
    double value = static_cast<double>(jvalue);
    return common_set_property(env, jproperty, MPV_FORMAT_DOUBLE, &value);
}

jni_func(jint, setPropertyBoolean, jstring jproperty, jboolean jvalue) {
    int value = jvalue == JNI_TRUE ? 1 : 0;
    return common_set_property(env, jproperty, MPV_FORMAT_FLAG, &value);
}

jni_func(jint, setPropertyString, jstring jproperty, jstring jvalue) {
    if (!jvalue)
        return NOVA_ERR_BAD_ARGUMENT;
    std::string storage = jstring_to_utf8(env, jvalue);
    const char *value = storage.c_str();
    return common_set_property(env, jproperty, MPV_FORMAT_STRING, &value);
}

jni_func(jint, observeProperty, jstring property, jint format) {
    CHECK_MPV_INIT_OR(NOVA_ERR_NOT_CREATED);
    if (!property)
        return NOVA_ERR_BAD_ARGUMENT;
    std::string prop = jstring_to_utf8(env, property);
    int result = mpv_observe_property(g_mpv, 0, prop.c_str(), (mpv_format)format);
    if (result < 0)
        ALOGE("mpv_observe_property(%s) format %d returned error %s", prop.c_str(), format, mpv_error_string(result));
    return result;
}
