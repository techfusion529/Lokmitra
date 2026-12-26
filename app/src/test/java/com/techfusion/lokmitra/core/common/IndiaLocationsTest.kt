package com.techfusion.lokmitra.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IndiaLocationsTest {

    @Test
    fun `all 36 states and union territories have non-empty districts`() {
        assertEquals(36, IndiaLocations.states.size)
        IndiaLocations.states.forEach { state ->
            val districts = IndiaLocations.districtsFor(state)
            assertTrue("Expected districts for $state", districts.isNotEmpty())
        }
    }

    @Test
    fun `normalizes hindi and case-insensitive state and district names`() {
        val state = IndiaLocations.normalizeState("उत्तर प्रदेश")
        assertEquals("Uttar Pradesh", state)
        assertEquals("Varanasi", IndiaLocations.normalizeDistrict("वाराणसी", state))
        assertEquals("Pune", IndiaLocations.normalizeDistrict("pune", "maharashtra"))
    }
}
