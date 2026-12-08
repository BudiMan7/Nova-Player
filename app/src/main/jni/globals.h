#pragma once

#include <jni.h>
#include <atomic>

#include <mpv/client.h>

extern JavaVM *g_vm;
extern mpv_handle *g_mpv;
extern std::atomic<bool> g_event_thread_request_exit;

// Error codes returned by the bridge itself. They are outside libmpv's range (> -100)
// and mirrored in app/src/main/java/app/nova/player/mpv/MpvError.kt.
#define NOVA_ERR_NATIVE_UNAVAILABLE (-1000)  // Kotlin side only: libraries failed to load
#define NOVA_ERR_ALREADY_CREATED    (-1001)
#define NOVA_ERR_NOT_CREATED        (-1002)
#define NOVA_ERR_BAD_ARGUMENT       (-1003)
#define NOVA_ERR_ENVIRONMENT        (-1004)  // JavaVM / JNI cache / thread setup failed
