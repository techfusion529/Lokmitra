package com.techfusion.lokmitra.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLanguageTest {

    @Test
    fun `includes all 22 scheduled Indian languages plus English`() {
        assertEquals(23, AppLanguage.entries.size)
        assertEquals(11, AppLanguage.mvpLanguages.size)
        assertEquals(12, AppLanguage.extendedLanguages.size)
        assertEquals(AppLanguage.TAMIL, AppLanguage.fromCode("ta-IN"))
        assertEquals(AppLanguage.ODIA, AppLanguage.fromCode("or-IN"))
        assertTrue(AppLanguage.TAMIL.supportsMayura)
        assertFalse(AppLanguage.ASSAMESE.supportsMayura)
    }
}
