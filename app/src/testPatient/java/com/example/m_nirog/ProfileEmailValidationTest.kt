package com.example.m_nirog

import com.example.m_nirog.ui.viewmodels.ProfileValidators
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileEmailValidationTest {
    @Test
    fun acceptsBlankOrValidEmailAndRejectsMalformed() {
        assertTrue(ProfileValidators.isValidEmailOrBlank(""))
        assertTrue(ProfileValidators.isValidEmailOrBlank("   "))
        assertTrue(ProfileValidators.isValidEmailOrBlank("areej.shrestha@mnirog.com"))
        assertFalse(ProfileValidators.isValidEmailOrBlank("not-an-email"))
        assertFalse(ProfileValidators.isValidEmailOrBlank("user@domain"))
    }
}
