package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.SegahThemeId

class SegahPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("segah_prefs", Context.MODE_PRIVATE)

    var serverBaseUrl: String
        get() = prefs.getString(KEY_SERVER_URL, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_SERVER_URL, normalizeServerUrl(value)).apply()
        }

    var lastThemeId: SegahThemeId
        get() = SegahThemeId.fromId(prefs.getString(KEY_LAST_THEME, SegahThemeId.CLASSIC_LIGHT.id))
        set(value) {
            prefs.edit().putString(KEY_LAST_THEME, value.id).apply()
        }

    var notificationsEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIFS_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_NOTIFS_ENABLED, value).commit()
        }

    var lastUsername: String
        get() = prefs.getString(KEY_LAST_USERNAME, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_LAST_USERNAME, value.trim()).apply()
        }

    var lastNotifiedId: String
        get() = prefs.getString(KEY_LAST_NOTIFIED_ID, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_LAST_NOTIFIED_ID, value).commit()
        }

    var lastNotifiedAtMs: Long
        get() = prefs.getLong(KEY_LAST_NOTIFIED_AT_MS, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_NOTIFIED_AT_MS, value).commit()
        }

    var lastSnapshotVersion: Long
        get() = prefs.getLong(KEY_LAST_SNAPSHOT_VERSION, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_SNAPSHOT_VERSION, value).commit()
        }

    var examTitle: String
        get() = prefs.getString(KEY_EXAM_TITLE, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_EXAM_TITLE, value.trim()).apply()
        }

    var examTargetIso: String
        get() = prefs.getString(KEY_EXAM_DATE, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_EXAM_DATE, value.trim()).apply()
        }

    companion object {
        private const val KEY_SERVER_URL = "server_base_url"
        private const val KEY_LAST_THEME = "last_theme_id"
        private const val KEY_NOTIFS_ENABLED = "notifs_enabled"
        private const val KEY_LAST_USERNAME = "last_username"
        private const val KEY_LAST_NOTIFIED_ID = "last_notified_id"
        private const val KEY_LAST_NOTIFIED_AT_MS = "last_notified_at_ms"
        private const val KEY_LAST_SNAPSHOT_VERSION = "last_snapshot_version"
        private const val KEY_EXAM_TITLE = "exam_title"
        private const val KEY_EXAM_DATE = "exam_target_iso"

        fun normalizeServerUrl(raw: String): String {
            var trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            if (!trimmed.startsWith("http://", ignoreCase = true) &&
                !trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed = "https://$trimmed"
            }
            // Strip trailing api/index.php if user pasted full endpoint
            trimmed = trimmed.replace(Regex("/api/index\\.php.*$", RegexOption.IGNORE_CASE), "")
            trimmed = trimmed.replace(Regex("/api/?$", RegexOption.IGNORE_CASE), "")
            return trimmed.trimEnd('/')
        }
    }
}
