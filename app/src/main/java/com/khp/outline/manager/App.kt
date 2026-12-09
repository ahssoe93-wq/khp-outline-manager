package com.khp.outline.manager

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.room.Room
import com.khp.outline.manager.api.OutlineApi
import com.khp.outline.manager.data.AppDatabase
import com.khp.outline.manager.data.MIGRATION_1_2
import com.khp.outline.manager.data.MIGRATION_2_3
import com.khp.outline.manager.data.MIGRATION_3_4
import com.khp.outline.manager.data.MIGRATION_4_5
import com.khp.outline.manager.data.MIGRATION_5_6
import com.khp.outline.manager.data.SecureStore
import com.khp.outline.manager.data.canPostNotifications
import com.khp.outline.manager.data.createAlertNotificationChannel
import com.khp.outline.manager.domain.SharedPrefsRecentUseStore
import com.khp.outline.manager.repository.OutlineRepository
import com.khp.outline.manager.worker.scheduleServerHealth

class App : Application() {

    val api: OutlineApi by lazy { OutlineApi() }
    val secureStore: SecureStore by lazy { SecureStore(this) }

    val db: AppDatabase by lazy {
        Room.databaseBuilder(this, AppDatabase::class.java, "khp-outline-manager.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
            .fallbackToDestructiveMigration()
            .build()
    }

    // v1.0.11: the recently-used dot baselines live in SharedPreferences
    // (survives app updates); the repository default is in-memory only.
    val repository: OutlineRepository by lazy {
        OutlineRepository(api, db, secureStore, SharedPrefsRecentUseStore(this))
    }

    override fun onCreate() {
        super.onCreate()
        // v1.0.16 (Phase 3): the alert notification channel + the
        // server-down watch (only when its toggle is on — default ON
        // where the notification permission is already granted).
        createAlertNotificationChannel(this)
        if (isServerDownAlertsEnabled(this)) scheduleServerHealth(this)
        // Apply the saved in-app language (Burmese first is the default on
        // first run when the device locale is Burmese).
        val prefs = getSharedPreferences("khp_prefs", MODE_PRIVATE)
        val lang = prefs.getString("language", null)
        if (lang.isNullOrEmpty()) {
            val deviceLang = resources.configuration.locales.get(0)?.language
            val tag = if (deviceLang == "my") "my" else ""
            prefs.edit().putString("language", tag).apply()
            if (tag.isNotEmpty()) AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
        } else {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang))
        }
    }

    companion object {
        fun setLanguage(app: Application, tag: String) {
            app.getSharedPreferences("khp_prefs", MODE_PRIVATE)
                .edit().putString("language", tag).apply()
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
        }

        /** v1.0.4: dark mode preference (default dark). */
        fun isDarkMode(app: Application): Boolean =
            app.getSharedPreferences("khp_prefs", MODE_PRIVATE)
                .getBoolean("dark_mode", true)

        fun setDarkMode(app: Application, dark: Boolean) {
            app.getSharedPreferences("khp_prefs", MODE_PRIVATE)
                .edit().putBoolean("dark_mode", dark).apply()
        }

        /** v1.0.4: App Lock (PIN) enabled flag. */
        fun isAppLockEnabled(app: Application): Boolean =
            app.getSharedPreferences("khp_prefs", MODE_PRIVATE)
                .getBoolean("app_lock", false)

        fun setAppLockEnabled(app: Application, enabled: Boolean) {
            app.getSharedPreferences("khp_prefs", MODE_PRIVATE)
                .edit().putBoolean("app_lock", enabled).apply()
        }

        /**
         * v1.0.16 (Phase 2, item 3): fingerprint unlock for the App
         * Lock — default OFF. A plain flag only: the PIN hash stays
         * the only credential (SecureStore), fingerprint just unlocks
         * with it as fallback. Turning this off returns to PIN-only.
         */
        fun isFingerprintUnlockEnabled(app: Application): Boolean =
            app.getSharedPreferences("khp_prefs", MODE_PRIVATE)
                .getBoolean("fingerprint_unlock", false)

        fun setFingerprintUnlockEnabled(app: Application, enabled: Boolean) {
            app.getSharedPreferences("khp_prefs", MODE_PRIVATE)
                .edit().putBoolean("fingerprint_unlock", enabled).apply()
        }

        /** v1.0.4: hide expired keys from the list (default off). */
        fun isHideExpired(app: Application): Boolean =
            app.getSharedPreferences("khp_prefs", MODE_PRIVATE)
                .getBoolean("hide_expired", false)

        fun setHideExpired(app: Application, hide: Boolean) {
            app.getSharedPreferences("khp_prefs", MODE_PRIVATE)
                .edit().putBoolean("hide_expired", hide).apply()
        }

        /**
         * v1.0.16 (Phase 3): alert toggles, all independent, all in
         * SharedPreferences "khp_prefs".
         * - Leak detective + GB-out prediction: default ON.
         * - Server-down: default ON where the notification permission
         *   is already granted, otherwise OFF until granted (the
         *   stored value, once the user has toggled it, always wins).
         */
        fun isLeakAlertsEnabled(app: Application): Boolean =
            app.getSharedPreferences("khp_prefs", MODE_PRIVATE)
                .getBoolean("alert_leak_enabled", true)

        fun setLeakAlertsEnabled(app: Application, enabled: Boolean) {
            app.getSharedPreferences("khp_prefs", MODE_PRIVATE)
                .edit().putBoolean("alert_leak_enabled", enabled).apply()
        }

        fun isGbPredictionEnabled(app: Application): Boolean =
            app.getSharedPreferences("khp_prefs", MODE_PRIVATE)
                .getBoolean("alert_gb_prediction_enabled", true)

        fun setGbPredictionEnabled(app: Application, enabled: Boolean) {
            app.getSharedPreferences("khp_prefs", MODE_PRIVATE)
                .edit().putBoolean("alert_gb_prediction_enabled", enabled).apply()
        }

        fun isServerDownAlertsEnabled(app: Application): Boolean {
            val prefs = app.getSharedPreferences("khp_prefs", MODE_PRIVATE)
            return if (prefs.contains("alert_server_down_enabled")) {
                prefs.getBoolean("alert_server_down_enabled", true)
            } else {
                canPostNotifications(app)
            }
        }

        fun setServerDownAlertsEnabled(app: Application, enabled: Boolean) {
            app.getSharedPreferences("khp_prefs", MODE_PRIVATE)
                .edit().putBoolean("alert_server_down_enabled", enabled).apply()
        }
    }
}
