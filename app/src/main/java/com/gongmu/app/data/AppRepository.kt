package com.gongmu.app.data

import android.content.Context
import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream

/**
 * Offline-first local account store.
 *
 * Each phone number owns a complete AppData snapshot (profile, orders, favorites,
 * own projects and comments). Snapshots are intentionally stored separately so
 * switching accounts never leaks one creator's data into another account.
 *
 * A real production build should replace this with authenticated server accounts;
 * here everything stays on-device for an offline demo.
 */
class AppRepository(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("gongmu_demo_store", Context.MODE_PRIVATE)

    init {
        migrateLegacySnapshot()
    }

    @Synchronized
    fun ensureDemoAccount(): AppData {
        loadAccount(DEMO_PHONE)?.let { return it }
        val seeded = SeedData.seed()
        saveAccount(DEMO_PHONE, seeded)
        return seeded
    }

    fun activePhone(): String? = prefs.getString(KEY_ACTIVE_PHONE, null)

    fun setActivePhone(phone: String?) {
        prefs.edit().apply {
            if (phone == null) remove(KEY_ACTIVE_PHONE) else putString(KEY_ACTIVE_PHONE, phone)
        }.apply()
    }

    fun accountExists(phone: String): Boolean = prefs.contains(accountKey(phone))

    fun accountPhones(): List<String> =
        prefs.all.keys
            .filter { it.startsWith(KEY_ACCOUNT_PREFIX) }
            .map { it.removePrefix(KEY_ACCOUNT_PREFIX) }
            .filter { it.isNotEmpty() }

    @Synchronized
    fun loadAccount(phone: String): AppData? {
        return decodeObject(prefs.getString(accountKey(phone), null), AppData::class.java)
    }

    @Synchronized
    fun saveAccount(phone: String, data: AppData) {
        prefs.edit()
            .putString(accountKey(phone), encodeObject(data))
            .apply()
    }

    @Synchronized
    fun loadExtras(phone: String): AccountExtras? =
        decodeObject(prefs.getString(extrasKey(phone), null), AccountExtras::class.java)

    @Synchronized
    fun saveExtras(phone: String, extras: AccountExtras) {
        prefs.edit()
            .putString(extrasKey(phone), encodeObject(extras))
            .apply()
    }

    @Synchronized
    fun loadOps(): OpsState? =
        decodeObject(prefs.getString(KEY_OPS_STATE, null), OpsState::class.java)

    @Synchronized
    fun saveOps(ops: OpsState) {
        prefs.edit()
            .putString(KEY_OPS_STATE, encodeObject(ops))
            .apply()
    }

    private fun encodeObject(data: Any): String {
        val bytes = ByteArrayOutputStream().use { buffer ->
            ObjectOutputStream(buffer).use { it.writeObject(data) }
            buffer.toByteArray()
        }
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    private fun <T : Any> decodeObject(raw: String?, clazz: Class<T>): T? {
        if (raw == null) return null
        return try {
            val bytes = Base64.decode(raw, Base64.DEFAULT)
            val value = ObjectInputStream(ByteArrayInputStream(bytes)).use { it.readObject() }
            if (clazz.isInstance(value)) clazz.cast(value) else null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * v0.2.0 stored one fixed-account snapshot under "state_v1". On upgrade, move
     * it under the seed demo phone so existing local changes are not lost.
     */
    private fun migrateLegacySnapshot() {
        val raw = prefs.getString(KEY_LEGACY_STATE, null) ?: return
        if (!accountExists(DEMO_PHONE)) {
            decodeObject(raw, AppData::class.java)?.let { saveAccount(DEMO_PHONE, it) }
        }
        prefs.edit().remove(KEY_LEGACY_STATE).apply()
    }

    private fun accountKey(phone: String): String = "$KEY_ACCOUNT_PREFIX$phone"

    private fun extrasKey(phone: String): String = "extras_v1_$phone"

    private companion object {
        const val KEY_LEGACY_STATE = "state_v1"
        const val KEY_ACTIVE_PHONE = "active_phone_v1"
        const val KEY_ACCOUNT_PREFIX = "account_v1_"
        const val KEY_OPS_STATE = "ops_state_v1"
    }
}
