package com.mnirog.backend

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BookingLifecycleAndSlotsTest {
    @Test
    fun `validates optional profile email cleanly`() {
        assertTrue(BookingLifecycleService.isValidEmailOrBlank(""))
        assertTrue(BookingLifecycleService.isValidEmailOrBlank("   "))
        assertTrue(BookingLifecycleService.isValidEmailOrBlank("sita.sharma@example.com"))
        assertFalse(BookingLifecycleService.isValidEmailOrBlank("not-an-email"))
        assertFalse(BookingLifecycleService.isValidEmailOrBlank("missing@domain"))
    }

    @Test
    fun `cancellation allowed before arrival or collection`() {
        assertTrue(BookingLifecycleService.canCancelBooking("PENDING_PAYMENT", null))
        assertTrue(BookingLifecycleService.canCancelBooking("PAID", null))
        assertTrue(BookingLifecycleService.canCancelBooking("PICKER_ASSIGNED", null))
        assertTrue(BookingLifecycleService.canCancelBooking("PICKER_ASSIGNED", "ASSIGNED"))

        assertFalse(BookingLifecycleService.canCancelBooking("PICKER_ASSIGNED", "ARRIVED"))
        assertFalse(BookingLifecycleService.canCancelBooking("PICKER_ASSIGNED", "COLLECTED"))
        assertFalse(BookingLifecycleService.canCancelBooking("SAMPLE_COLLECTED", "COLLECTED"))
        assertFalse(BookingLifecycleService.canCancelBooking("COMPLETED", "COLLECTED"))
    }

    @Test
    fun `reschedule allowed before arrival or when recollection required`() {
        assertTrue(BookingLifecycleService.canRescheduleBooking("PENDING_PAYMENT", null))
        assertTrue(BookingLifecycleService.canRescheduleBooking("PAID", null))
        assertTrue(BookingLifecycleService.canRescheduleBooking("PICKER_ASSIGNED", null))
        assertTrue(BookingLifecycleService.canRescheduleBooking("PICKER_ASSIGNED", "ASSIGNED"))
        assertTrue(BookingLifecycleService.canRescheduleBooking("RECOLLECTION_REQUIRED", "RECOLLECTION_REQUIRED"))

        assertFalse(BookingLifecycleService.canRescheduleBooking("PICKER_ASSIGNED", "ARRIVED"))
        assertFalse(BookingLifecycleService.canRescheduleBooking("SAMPLE_COLLECTED", "COLLECTED"))
        assertFalse(BookingLifecycleService.canRescheduleBooking("AT_LAB", "COLLECTED"))
        assertFalse(BookingLifecycleService.canRescheduleBooking("COMPLETED", "COLLECTED"))
        assertFalse(BookingLifecycleService.canRescheduleBooking("CANCELLED", null))
    }
}
