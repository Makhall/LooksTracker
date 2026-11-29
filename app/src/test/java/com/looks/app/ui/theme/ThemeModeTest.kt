package com.looks.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeModeTest {
    @Test
    fun `parses known values case-insensitively`() {
        assertEquals(ThemeMode.System, ThemeMode.from("system"))
        assertEquals(ThemeMode.Light, ThemeMode.from("LIGHT"))
        assertEquals(ThemeMode.Dark, ThemeMode.from("Dark"))
    }

    @Test
    fun `falls back to system for missing or unknown values`() {
        assertEquals(ThemeMode.System, ThemeMode.from(null))
        assertEquals(ThemeMode.System, ThemeMode.from("sepia"))
    }
}
