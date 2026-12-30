package com.gongmu.app.data.remote

import android.content.Context
import android.util.Base64
import com.gongmu.app.data.AccountExtras
import com.gongmu.app.data.AppData
import com.gongmu.app.data.OpsState
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable

/**
 * Last-known remote snapshot, cached per *phone number* in a SharedPreferences
 * file that is completely separate from the local demo store
 * (`gongmu_demo_store`). Remote data never lands in local demo accounts.
 */
data class RemoteSnapshot(
    val data: AppData,
    val extras: AccountExtras,
    val ops: OpsState,
    val syncedAt: Long,
) : Serializable

class RemoteCacheStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("gongmu_remote_cache_v1", Context.MODE_PRIVATE)

    @Synchronized
    fun load(phone: String): RemoteSnapshot? {
        val raw = prefs.getString(key(phone), null) ?: return null
        return try {
            val bytes = Base64.decode(raw, Base64.DEFAULT)
            val value = ObjectInputStream(ByteArrayInputStream(bytes)).use { it.readObject() }
            value as? RemoteSnapshot
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun save(phone: String, snapshot: RemoteSnapshot) {
        try {
            val bytes = ByteArrayOutputStream().use { buffer ->
                ObjectOutputStream(buffer).use { it.writeObject(snapshot) }
                buffer.toByteArray()
            }
            prefs.edit().putString(key(phone), Base64.encodeToString(bytes, Base64.NO_WRAP)).apply()
        } catch (_: Exception) {
            // A cache write failure must never break a successful server call.
        }
    }

    @Synchronized
    fun clear(phone: String) {
        prefs.edit().remove(key(phone)).apply()
    }

    private fun key(phone: String): String = "snapshot_v1_$phone"
}
