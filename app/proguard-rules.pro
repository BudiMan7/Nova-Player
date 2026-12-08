# The JNI layer looks MpvLib up by name and calls its static callbacks from native code.
-keep class app.nova.player.mpv.MpvLib { *; }
-keepclasseswithmembernames class * { native <methods>; }
