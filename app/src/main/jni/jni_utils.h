#pragma once

#include <jni.h>
#include <string>

// Kotlin class that owns the native methods: app.nova.player.mpv.MpvLib
#define NOVA_JNI_CLASS "app/nova/player/mpv/MpvLib"
#define jni_func_name(name) Java_app_nova_player_mpv_MpvLib_##name
#define jni_func(return_type, name, ...) JNIEXPORT return_type JNICALL jni_func_name(name) (JNIEnv *env, jobject obj, ##__VA_ARGS__)

bool acquire_jni_env(JavaVM *vm, JNIEnv **env);
// Returns false (with no pending Java exception) if a class or method could not be resolved.
bool init_methods_cache(JNIEnv *env);

// Standard-UTF-8 <-> jstring helpers (see utf8.h for why NewStringUTF is not used).
std::string jstring_to_utf8(JNIEnv *env, jstring s);
jstring utf8_to_jstring(JNIEnv *env, const char *s);

// Clears and logs a pending Java exception, so one failing callback cannot kill the event thread.
void clear_pending_exception(JNIEnv *env, const char *where);

#ifndef UTIL_EXTERN
#define UTIL_EXTERN extern
#endif

UTIL_EXTERN jclass java_Integer, java_Double, java_Boolean;
UTIL_EXTERN jmethodID java_Integer_init, java_Double_init, java_Boolean_init;

UTIL_EXTERN jclass mpv_MpvLib;
UTIL_EXTERN jmethodID mpv_MpvLib_eventProperty_S,
	mpv_MpvLib_eventProperty_Sb,
	mpv_MpvLib_eventProperty_Sl,
	mpv_MpvLib_eventProperty_Sd,
	mpv_MpvLib_eventProperty_SS,
	mpv_MpvLib_event,
	mpv_MpvLib_eventEndFile,
	mpv_MpvLib_logMessage_SiS;
