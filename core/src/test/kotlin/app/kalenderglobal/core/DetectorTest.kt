package app.kalenderglobal.core

import app.kalenderglobal.core.detect.CountryDetector
import app.kalenderglobal.core.detect.DeviceSignals
import app.kalenderglobal.core.detect.SignalSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DetectorTest {
    private val supported = listOf("ID", "JP", "US")

    @Test fun simWinsOverLocale() {
        val g = CountryDetector.detect(DeviceSignals(simCountry = "id", localeCountry = "US", timeZoneId = "Asia/Jakarta"), supported)
        assertEquals("ID", g.country)
        assertEquals(SignalSource.SIM, g.source)
        assertEquals(listOf("ID", "US"), g.seen)
    }

    @Test fun timeZoneFallback() {
        val g = CountryDetector.detect(DeviceSignals(timeZoneId = "Asia/Makassar"), supported)
        assertEquals("ID", g.country)
        assertEquals(SignalSource.TIME_ZONE, g.source)
        assertEquals("US", CountryDetector.detect(DeviceSignals(timeZoneId = "America/Chicago"), supported).country)
    }

    @Test fun unsupportedSimFallsThroughToSupportedSignal() {
        val g = CountryDetector.detect(DeviceSignals(simCountry = "kr", localeCountry = "JP"), supported)
        assertEquals("JP", g.country)
        assertEquals(listOf("KR", "JP"), g.seen)
    }

    @Test fun nothingSupported() {
        assertNull(CountryDetector.detect(DeviceSignals(simCountry = "fr"), supported).country)
    }
}
