package dev.pocketgba.app

data class RomEntry(val uri: String, val title: String)

data class PlayerSettings(
    val fastForward: Float = 2f,
    val aspectRatio: String = "Original",
    val smoothPixels: Boolean = false,
    val autoSave: Boolean = true,
    val skin: String = "Mint",
    val controlSize: Float = 1f,
    val controlOpacity: Float = 0.85f,
    val touchLayout: String = "Standard",
    val appLogo: String = "Portal"
)
