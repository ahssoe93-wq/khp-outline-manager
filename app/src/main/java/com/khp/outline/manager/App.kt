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
import com.khp.outline.manager.data.SecureStore
import com.khp.outline.manager.domain.SharedPrefsRecentUseStore
import com.khp.outline.manager.repository.OutlineRepository

class App : Application() {

    val api: OutlineApi by lazy { OutlineApi() }
    val secureStore: SecureStore by lazy { SecureStore(this) }

    val db: AppDatabase by lazy {
        Room.databaseBuilder(this, AppDatabase::class.java, "khp-outline-manager.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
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

        /** v1.0.4: hide expired keys from the list (default off). */
        fun isHideExpired(app: Application): Boolean =
            app.getSharedPreferences("khp_prefs", MODE_PRIVATE)
                .getBoolean("hide_expired", false)

        fun setHideExpired(app: Application, hide: Boolean) {
            app.getSharedPreferences("khp_prefs", MODE_PRIVATE)
                .edit().putBoolean("hide_expired", hide).apply()
        }

        /** v1.0.8: last in-app update check (epoch ms, 0 = never). The
         *  automatic check runs at most once a day; a manual check also
         *  refreshes this time. */
        fun getLastUpdateCheck(app: Application): Long =
            app.getSharedPreferences("khp_prefs", MODE_PRIVATE)
                .getLong("last_update_check", 0L)

        fun setLastUpdateCheck(app: Application, epochMs: Long) {
            app.getSharedPreferences("khp_prefs", MODE_PRIVATE)
                .edit().putLong("last_update_check", epochMs).apply()
        }
    }
}
