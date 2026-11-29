package com.looks.app.ui.theme

enum class ThemeMode {
    System,
    Light,
    Dark,
    ;

    companion object {
        fun from(value: String?): ThemeMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: System
    }
}
