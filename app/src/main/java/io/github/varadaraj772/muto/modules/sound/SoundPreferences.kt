package io.github.varadaraj772.muto.modules.sound

import android.content.Context
import android.content.SharedPreferences

/**
 * Thin, synchronous wrapper over the legacy SharedPreferences storage.
 *
 * The keys and defaults are intentionally unchanged from Muto 1.x so existing
 * users keep their scenario configuration after the update.
 */
class SoundPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(Scenario.PREFS, Context.MODE_PRIVATE)

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (!enabled) prefs.edit().remove(KEY_DEBUG).apply()
    }

    fun pausedUntil(): Long = prefs.getLong(KEY_PAUSED_UNTIL, 0L)

    fun isPaused(): Boolean = System.currentTimeMillis() < pausedUntil()

    fun setPausedUntil(epochMillis: Long) {
        prefs.edit().putLong(KEY_PAUSED_UNTIL, epochMillis).apply()
    }

    fun clearPause() {
        prefs.edit().remove(KEY_PAUSED_UNTIL).apply()
    }

    fun scenarioFor(placement: Placement, screenOn: Boolean): String {
        val key = Scenario.key(placement, screenOn)
        return prefs.getString(key, Scenario.default(placement, screenOn)) ?: Scenario.default(placement, screenOn)
    }

    fun setScenario(placement: Placement, screenOn: Boolean, mode: String) {
        prefs.edit().putString(Scenario.key(placement, screenOn), mode).apply()
    }

    fun debugState(): String? = prefs.getString(KEY_DEBUG, null)

    fun setDebugState(value: String) {
        prefs.edit().putString(KEY_DEBUG, value).apply()
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        const val KEY_ENABLED = "enabled"
        const val KEY_PAUSED_UNTIL = "paused_until"
        const val KEY_DEBUG = "debug_state"
        const val PAUSE_DURATION_MS = 60 * 60 * 1000L
    }
}
