package com.amperly.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** User preferences (not secret, but kept in the same encrypted file for simplicity). */
@Serializable
data class Settings(
    val refreshMinutes: Int = 30,
    val notifyChargeDone: Boolean = true,
    val notifyChargeStarted: Boolean = false,
    val notifyLowBattery: Boolean = true,
    val lowBatteryThreshold: Int = 20,
    val hvacTemperature: Double = 21.0,
)

/** Account/session data. Everything here lives only in the encrypted on-device store. */
@Serializable
data class Session(
    val email: String = "",
    /** Only kept when the user opts in to automatic re-login. */
    val password: String = "",
    val country: String = "IT",
    /** Gigya login token (sessionInfo.cookieValue). */
    val loginToken: String = "",
    val gmid: String = "",
    val ucid: String = "",
    val personId: String = "",
    val accountId: String = "",
    val vehicles: List<Vehicle> = emptyList(),
    val vin: String = "",
    val demo: Boolean = false,
) {
    val loggedIn: Boolean get() = demo || (loginToken.isNotBlank() && accountId.isNotBlank() && vin.isNotBlank())
    val vehicle: Vehicle? get() = vehicles.firstOrNull { it.vin == vin }
}

/** Remembered state used by the background checker to detect transitions. */
@Serializable
data class NotifyState(
    val wasCharging: Boolean = false,
    val lowNotified: Boolean = false,
)

class Store(context: Context) {
    private val prefs: SharedPreferences = run {
        val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            context, "amperly_secure", key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    private inline fun <reified T> read(key: String, default: T): T =
        prefs.getString(key, null)?.let { runCatching { JSON.decodeFromString<T>(it) }.getOrNull() } ?: default

    private inline fun <reified T> write(key: String, value: T) =
        prefs.edit { putString(key, JSON.encodeToString(value)) }

    var session: Session
        get() = read("session", Session())
        set(v) = write("session", v)

    var settings: Settings
        get() = read("settings", Settings())
        set(v) = write("settings", v)

    var snapshot: Snapshot?
        get() = read<Snapshot?>("snapshot", null)
        set(v) = if (v == null) prefs.edit { remove("snapshot") } else write("snapshot", v)

    var notifyState: NotifyState
        get() = read("notify", NotifyState())
        set(v) = write("notify", v)

    var jwt: String
        get() = prefs.getString("jwt", "") ?: ""
        set(v) = prefs.edit { putString("jwt", v) }

    var jwtExpiry: Long
        get() = prefs.getLong("jwt_exp", 0)
        set(v) = prefs.edit { putLong("jwt_exp", v) }

    fun clearAccount() {
        val keepSettings = settings
        prefs.edit { clear() }
        settings = keepSettings
    }

    companion object {
        val JSON = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false; isLenient = true }
    }
}
