package com.example.m_nirog

import com.example.m_nirog.navigation.StaffRoutes
import com.example.m_nirog.navigation.homeRouteForStaffRole
import org.junit.Assert.assertEquals
import org.junit.Test

class StaffRoleRoutingTest {
    @Test
    fun `maps each staff role to its dedicated workspace and blocks patient`() {
        assertEquals(StaffRoutes.PICKER_LIST, homeRouteForStaffRole("PICKER"))
        assertEquals(StaffRoutes.DISPATCHER, homeRouteForStaffRole("DISPATCHER"))
        assertEquals(StaffRoutes.LAB, homeRouteForStaffRole("LAB"))
        assertEquals(StaffRoutes.DOCTOR, homeRouteForStaffRole("DOCTOR"))
        assertEquals(StaffRoutes.ADMIN, homeRouteForStaffRole("ADMIN"))
        assertEquals(StaffRoutes.LOGIN, homeRouteForStaffRole("PATIENT"))
        assertEquals(StaffRoutes.LOGIN, homeRouteForStaffRole(""))
    }
}
