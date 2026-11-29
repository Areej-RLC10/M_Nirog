package com.example.m_nirog

import com.example.m_nirog.core.AlertGroup
import com.example.m_nirog.core.NepalTime
import com.example.m_nirog.ui.screens.profileInitialsFor
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class UiPolishHelpersTest {
    @Test
    fun initialsFilterOutNumericTokens() {
        assertEquals("AL", profileInitialsFor("Arij Raj Lamichhane 11", "+9779800000011"))
        assertEquals("AR", profileInitialsFor("Arij", "+9779800000011"))
        assertEquals("11", profileInitialsFor("", "+9779800000011"))
        assertEquals("MN", profileInitialsFor("", ""))
    }

    @Test
    fun alertGroupingBucketsTodayThisWeekAndEarlierInNpt() {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kathmandu")).apply {
            set(2026, Calendar.NOVEMBER, 21, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val now = cal.timeInMillis
        val twoHoursAgo = now - 2 * 60 * 60 * 1000L
        val threeDaysAgo = now - 3 * 24 * 60 * 60 * 1000L
        val tenDaysAgo = now - 10 * 24 * 60 * 60 * 1000L

        assertEquals(AlertGroup.TODAY, NepalTime.classifyAlertGroup(twoHoursAgo, now))
        assertEquals(AlertGroup.THIS_WEEK, NepalTime.classifyAlertGroup(threeDaysAgo, now))
        assertEquals(AlertGroup.EARLIER, NepalTime.classifyAlertGroup(tenDaysAgo, now))
        assertEquals(AlertGroup.EARLIER, NepalTime.classifyAlertGroup(0L, now))
    }
}
