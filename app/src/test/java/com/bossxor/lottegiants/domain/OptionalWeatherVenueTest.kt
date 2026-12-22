package com.bossxor.lottegiants.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OptionalWeatherVenueTest {
    @Test fun unknownOptionalVenueDoesNotBecomeHomeOrThrow() {
        assertNull(knownStadiumName("가상 미등록 구장", "사직"))
        assertEquals("잠실", knownStadiumName("잠실야구장", "사직"))
        assertEquals("사직", knownStadiumName("", "사직"))
    }
}
