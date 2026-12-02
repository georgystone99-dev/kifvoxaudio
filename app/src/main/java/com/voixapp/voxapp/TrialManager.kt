package com.voixapp.voxapp

import android.content.Context
import android.content.SharedPreferences
import java.util.concurrent.TimeUnit

class TrialManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(TRIAL_PREFS_NAME, Context.MODE_PRIVATE)

    fun startTrial() {
        if (prefs.getLong(KEY_TRIAL_START_TIME, 0L) == 0L) {
            prefs.edit().putLong(KEY_TRIAL_START_TIME, System.currentTimeMillis()).apply()
        }
    }

    fun isTrialActive(): Boolean {
        if (prefs.getBoolean(KEY_LIFETIME_UNLOCK, false)) return true
        val start = prefs.getLong(KEY_TRIAL_START_TIME, 0L)
        return System.currentTimeMillis() - start < TRIAL_DURATION_MS
    }

    fun isTrialExpired(): Boolean = !isTrialActive()

    fun isLifetimeUnlocked(): Boolean = prefs.getBoolean(KEY_LIFETIME_UNLOCK, false)

    fun getTrialRemainingMillis(): Long {
        if (isTrialActive()) {
            val start = prefs.getLong(KEY_TRIAL_START_TIME, 0L)
            return (TRIAL_DURATION_MS - (System.currentTimeMillis() - start)).coerceAtLeast(0L)
        }
        return 0L
    }

    fun unlockWithOfflineCode(code: String): Boolean {
        return if (code.trim().equals(OFFLINE_UNLOCK_CODE, ignoreCase = true)) {
            prefs.edit().putBoolean(KEY_LIFETIME_UNLOCK, true).apply()
            true
        } else {
            false
        }
    }

    companion object {
        const val TRIAL_DURATION_DAYS = 14L
        const val OFFLINE_UNLOCK_CODE = "VOX-LIFETIME-2026"
        private const val TRIAL_PREFS_NAME = "voxapp_trial_prefs"
        private const val KEY_TRIAL_START_TIME = "trial_start_time"
        private const val KEY_LIFETIME_UNLOCK = "trial_lifetime_unlock"
        private val TRIAL_DURATION_MS = TimeUnit.DAYS.toMillis(TRIAL_DURATION_DAYS)
    }
}
