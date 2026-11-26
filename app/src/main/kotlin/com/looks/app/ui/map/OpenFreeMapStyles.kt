package com.looks.app.ui.map

object OpenFreeMapStyles {
  const val LIGHT = "https://tiles.openfreemap.org/styles/liberty"
  const val DARK = "https://tiles.openfreemap.org/styles/dark"

  fun forDarkMode(dark: Boolean): String = if (dark) DARK else LIGHT
}
