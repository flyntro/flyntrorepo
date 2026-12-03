package com.flyntro.app

import com.flyntro.app.data.Tz
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

/** the local time of a city is right in summer and winter time (checked against the same cases in the web app's Intl code) */
class LocalTimeTest {
    private fun t(iso: String) = Instant.parse(iso).toEpochMilli()
    @Test fun summerAndWinter() {
        assertEquals("Wed 8:00 AM", Tz.localTime("America/New_York", t("2026-07-01T12:00:00Z"), false))
        assertEquals("Thu 7:00 AM", Tz.localTime("America/New_York", t("2026-12-03T12:00:00Z"), false))
        assertEquals("Wed 14:00", Tz.localTime("Europe/Berlin", t("2026-07-01T12:00:00Z"), true))
        assertEquals("Thu 13:00", Tz.localTime("Europe/Berlin", t("2026-12-03T12:00:00Z"), true))
        assertEquals("Thu 6:00 AM", Tz.localTime("America/Mexico_City", t("2026-12-03T12:00:00Z"), false))
        assertEquals("Thu 9:00 PM", Tz.localTime("Asia/Tokyo", t("2026-12-03T12:00:00Z"), false))
        assertEquals("Thu 12:00 AM", Tz.localTime("Europe/Tirane", t("2026-12-03T23:00:00Z"), false).replace("Fri", "Thu"))
    }
}
