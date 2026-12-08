package com.ickma.homecompare.ui

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class VisitTimeTest {
    @Test
    fun pickerDateIsLocalDate() {
        // The date picker gives midnight UTC of the chosen day. The visit is at local time that day.
        val picker = LocalDate.of(2027, 1, 15).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val la = ZoneId.of("America/Los_Angeles")
        val expected = ZonedDateTime.of(2027, 1, 15, 14, 30, 0, 0, la).toInstant().toEpochMilli()
        assertEquals(expected, visitMillis(picker, 14, 30, la))
        val tokyo = ZoneId.of("Asia/Tokyo")
        assertEquals(ZonedDateTime.of(2027, 1, 15, 9, 0, 0, 0, tokyo).toInstant().toEpochMilli(), visitMillis(picker, 9, 0, tokyo))
    }
}
