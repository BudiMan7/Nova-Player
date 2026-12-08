package app.nova.player.mpv

/**
 * Options applied before `mpv_initialize`. Defaults follow upstream mpv-android's Android
 * configuration; they are a starting point that still has to be verified on a real device.
 */
data class MpvEngineConfig(
    /** `gpu` is the conservative choice; `gpu-next` is a later experiment. */
    val vo: String = "gpu",
    val hwdec: String = "mediacodec,mediacodec-copy",
    val hwdecCodecs: String = "h264,hevc,mpeg4,mpeg2video,vp8,vp9,av1",
    val ao: String = "audiotrack,opensles",
    /** Extra raw options, applied last. Only for experiments; names are not verified. */
    val extraOptions: Map<String, String> = emptyMap(),
) {
    /** Options in the order they are applied. */
    fun preInitOptions(): List<Pair<String, String>> = buildList {
        add(MpvOpt.VO to vo)
        add(MpvOpt.GPU_CONTEXT to "android")
        add(MpvOpt.OPENGL_ES to "yes")
        add(MpvOpt.HWDEC to hwdec)
        add(MpvOpt.HWDEC_CODECS to hwdecCodecs)
        add(MpvOpt.AO to ao)
        add(MpvOpt.AUDIO_SET_MEDIA_ROLE to "yes")
        // Keep the last frame on screen at end of file instead of idling (eof-reached turns true).
        add(MpvOpt.KEEP_OPEN to "yes")
        // A video-less window would fail before a Surface exists; enabled when one attaches.
        add(MpvOpt.FORCE_WINDOW to "no")
        add(MpvOpt.IDLE to "yes")
        addAll(extraOptions.toList())
    }
}
