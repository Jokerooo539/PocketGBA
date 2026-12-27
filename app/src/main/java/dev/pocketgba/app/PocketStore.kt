package dev.pocketgba.app

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

internal object PocketStore {
    private const val PREFS = "pocket_gba"
    private const val GAMES = "games"
    private const val SETTINGS = "settings"
    private const val LAST_SELECTED_GAME = "last_selected_game"

    fun loadGames(context: android.content.Context): List<RomEntry> = runCatching {
        val json = JSONArray(context.getSharedPreferences(PREFS, 0).getString(GAMES, "[]"))
        (0 until json.length()).mapNotNull { index ->
            json.optJSONObject(index)?.let { RomEntry(it.optString("uri"), it.optString("title")) }
        }.filter { it.uri.isNotBlank() }
    }.getOrDefault(emptyList())

    fun saveGames(context: android.content.Context, games: List<RomEntry>) {
        val json = JSONArray()
        games.forEach { game -> json.put(JSONObject().put("uri", game.uri).put("title", game.title)) }
        context.getSharedPreferences(PREFS, 0).edit().putString(GAMES, json.toString()).apply()
    }

    fun loadLastSelectedGame(context: Context): String? =
        context.getSharedPreferences(PREFS, 0).getString(LAST_SELECTED_GAME, null)

    fun saveLastSelectedGame(context: Context, uri: String?) {
        val editor = context.getSharedPreferences(PREFS, 0).edit()
        if (uri.isNullOrBlank()) editor.remove(LAST_SELECTED_GAME)
        else editor.putString(LAST_SELECTED_GAME, uri)
        editor.apply()
    }

    fun loadSettings(context: android.content.Context): PlayerSettings = readSettings(
        context.getSharedPreferences(PREFS, 0).getString(SETTINGS, null), PlayerSettings()
    )

    fun saveSettings(context: android.content.Context, settings: PlayerSettings) {
        context.getSharedPreferences(PREFS, 0).edit().putString(SETTINGS, settingsJson(settings).toString()).apply()
    }

    fun loadOverride(context: Context, uri: String, fallback: PlayerSettings): PlayerSettings {
        val preferences = context.getSharedPreferences(PREFS, 0)
        val stableKey = "game:${GameStorageKey.fromUri(uri)}"
        val stored = preferences.getString(stableKey, null)
        if (stored != null) return readSettings(stored, fallback)

        // Migrate the previous hashCode-based key without discarding user settings.
        val legacyKey = "game:${uri.hashCode()}"
        val legacy = preferences.getString(legacyKey, null) ?: return fallback
        preferences.edit().putString(stableKey, legacy).apply()
        return readSettings(legacy, fallback)
    }

    fun saveOverride(context: Context, uri: String, settings: PlayerSettings) {
        context.getSharedPreferences(PREFS, 0).edit()
            .putString("game:${GameStorageKey.fromUri(uri)}", settingsJson(settings).toString()).apply()
    }

    fun displayName(context: android.content.Context, uri: Uri): String {
        val cursor = context.contentResolver.query(uri, null, null, null, null)
        return cursor?.use {
            val index = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && it.moveToFirst()) it.getString(index) else null
        } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "GBA game"
    }

    private fun readSettings(raw: String?, fallback: PlayerSettings): PlayerSettings {
        if (raw == null) return fallback
        return runCatching {
            val json = JSONObject(raw)
            PlayerSettings(
                fastForward = json.optDouble("fastForward", fallback.fastForward.toDouble()).toFloat().coerceIn(2f, 8f),
                aspectRatio = json.optString("aspectRatio", fallback.aspectRatio),
                smoothPixels = json.optBoolean("smoothPixels", fallback.smoothPixels),
                autoSave = json.optBoolean("autoSave", fallback.autoSave),
                skin = json.optString("skin", fallback.skin),
                controlSize = json.optDouble("controlSize", fallback.controlSize.toDouble()).toFloat().coerceIn(0.8f, 1.05f),
                controlOpacity = json.optDouble("controlOpacity", fallback.controlOpacity.toDouble()).toFloat().coerceIn(0.35f, 1f),
                touchLayout = json.optString("touchLayout", fallback.touchLayout).let { if (it == "Flipped") it else "Standard" },
                appLogo = json.optString("appLogo", fallback.appLogo).let { if (it in brandLogoNames) it else "Portal" }
            )
        }.getOrDefault(fallback)
    }

    private fun settingsJson(settings: PlayerSettings) = JSONObject()
        .put("fastForward", settings.fastForward)
        .put("aspectRatio", settings.aspectRatio)
        .put("smoothPixels", settings.smoothPixels)
        .put("autoSave", settings.autoSave)
        .put("skin", settings.skin)
        .put("controlSize", settings.controlSize)
        .put("controlOpacity", settings.controlOpacity)
        .put("touchLayout", settings.touchLayout)
        .put("appLogo", settings.appLogo)
}

