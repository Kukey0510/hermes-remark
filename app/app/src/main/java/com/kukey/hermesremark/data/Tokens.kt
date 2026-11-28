package com.kukey.hermesremark.data

import android.content.Context

class Tokens(context: Context) {
    private val prefs = context.getSharedPreferences("connection", Context.MODE_PRIVATE)
    var baseUrl: String
        get() = prefs.getString("base_url", "https://") ?: "https://"
        set(value) { prefs.edit().putString("base_url", value.trimEnd('/')).apply() }
    var token: String
        get() = prefs.getString("app_token", "") ?: ""
        set(value) { prefs.edit().putString("app_token", value).apply() }
    var lastSyncAt: Long
        get() = prefs.getLong("last_sync_at", 0)
        set(value) { prefs.edit().putLong("last_sync_at", value).apply() }
    val configured get() = baseUrl.length > "https://".length && token.isNotBlank()
}
