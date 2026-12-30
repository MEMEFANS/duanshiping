package com.gongmu.app.data.remote

import android.content.Context

data class StoredRemoteSession(val token: String, val phone: String)

/** Saves only the opaque server session token for the remote mode; never a password or OTP. */
class RemoteSessionStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("gongmu_remote_session_v1", Context.MODE_PRIVATE)

    fun load(): StoredRemoteSession? {
        val token = prefs.getString("token", null).orEmpty()
        val phone = prefs.getString("phone", null).orEmpty()
        if (token.length < 32 || phone.isBlank()) return null
        return StoredRemoteSession(token = token, phone = phone)
    }

    fun save(token: String, phone: String) {
        prefs.edit().putString("token", token).putString("phone", phone).apply()
    }

    fun clear() {
        prefs.edit().remove("token").remove("phone").apply()
    }
}
