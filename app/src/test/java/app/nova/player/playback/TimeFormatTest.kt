package app.nova.player.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class TimeFormatTest {
    @Test fun minutesAndSeconds() = assertEquals("1:05", formatTime(65.9))
    @Test fun hours() = assertEquals("2:00:09", formatTime(7209.0))
    @Test fun zero() = assertEquals("0:00", formatTime(0.0))
    @Test fun unknownValues() {
        assertEquals("--:--", formatTime(null))
        assertEquals("--:--", formatTime(Double.NaN))
        assertEquals("--:--", formatTime(-1.0))
        assertEquals("--:--", formatTime(Double.POSITIVE_INFINITY))
    }
}
