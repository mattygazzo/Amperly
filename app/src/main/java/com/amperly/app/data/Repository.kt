package com.amperly.app.data

import android.content.Context
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.random.Random

/** The stored login no longer works and the user must sign in again. */
class SessionExpiredException(message: String) : IOException(message)

sealed interface LoginStep {
    data object Done : LoginStep
    /** A one-time code was e-mailed to [to] (two-factor authentication). */
    data class NeedCode(val to: String) : LoginStep
}

/**
 * Endpoints differ between models. The Megane E-Tech (XCB1VE) uses the newer "kcm" API for
 * charge control; other models use the classic "kca" car-adapter endpoints.
 * Source: the open-source renault-api project's per-model endpoint table.
 */
private class Caps(model: String) {
    val kcmCharge = model == "XCB1VE"
    val chargeStartPath = if (kcmCharge) "/kcm/v1/vehicles/{vin}/charge/start" else "/kca/car-adapter/v1/cars/{vin}/actions/charging-start"
    val chargeStopPath = if (kcmCharge) "/kcm/v1/vehicles/{vin}/charge/pause-resume" else "/kca/car-adapter/v1/cars/{vin}/actions/charging-start"
    val chargeScheduleSetPath = if (kcmCharge) "/kcm/v1/vehicles/{vin}/charge/schedule" else "/kca/car-adapter/v2/cars/{vin}/actions/charge-schedule"
    val hvacStopAction = if (model == "XCB1VE" || model == "A5E1AE") "stop" else "cancel"
}

class Repository(context: Context) {
    val store = Store(context)
    private val client = RenaultClient()
    private val jwtLock = Mutex()

    private val _snapshot = MutableStateFlow(store.snapshot)
    val snapshot: StateFlow<Snapshot?> = _snapshot.asStateFlow()

    private val _session = MutableStateFlow(store.session)
    val session: StateFlow<Session> = _session.asStateFlow()

    private val _settings = MutableStateFlow(store.settings)
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    fun updateSettings(f: (Settings) -> Settings) {
        val s = f(store.settings); store.settings = s; _settings.value = s
    }

    private fun saveSession(s: Session) { store.session = s; _session.value = s }

    // ------------------------------------------------------------ login

    private data class PendingTfa(
        val email: String, val password: String, val country: String, val remember: Boolean,
        val regToken: String, val gmid: String, val ucid: String, val assertion: String, val phvToken: String,
    )
    private var pending: PendingTfa? = null

    suspend fun login(email: String, password: String, country: String, remember: Boolean): LoginStep {
        val prev = store.session
        // keep the remembered-device ids if the same account signs in again
        val (gmid, ucid) = if (prev.email.equals(email, true)) prev.gmid to prev.ucid else "" to ""
        return try {
            val token = client.login(email, password, gmid, ucid)
            finishLogin(email, password, country, remember, token, gmid, ucid)
            LoginStep.Done
        } catch (e: GigyaException) {
            if (e.errorCode != 403101 || e.regToken == null) throw loginError(e)
            val (g, u) = client.deviceIds()
            val assertion = client.tfaInit(e.regToken, g, u)
            val target = client.tfaEmails(assertion, g, u).firstOrNull() ?: throw IOException("No e-mail available for verification")
            val phv = client.tfaSendCode(assertion, target.id, g, u)
            pending = PendingTfa(email, password, country, remember, e.regToken, g, u, assertion, phv)
            LoginStep.NeedCode(target.obfuscated)
        }
    }

    suspend fun submitCode(code: String): LoginStep {
        val p = pending ?: throw IOException("Verification expired, please sign in again")
        try {
            client.tfaComplete(p.assertion, p.phvToken, code.trim(), p.regToken, p.gmid, p.ucid)
        } catch (e: GigyaException) {
            throw IOException(if (e.errorCode == 400006) "Wrong verification code" else e.message)
        }
        val token = client.login(p.email, p.password, p.gmid, p.ucid)
        finishLogin(p.email, p.password, p.country, p.remember, token, p.gmid, p.ucid)
        pending = null
        return LoginStep.Done
    }

    private fun loginError(e: GigyaException) = IOException(
        when (e.errorCode) {
            403042 -> "Wrong e-mail or password"
            403120 -> "Account temporarily locked, try again later"
            403013 -> "Account not verified: confirm your e-mail with Renault first"
            else -> e.message ?: "Login failed"
        }
    )

    private suspend fun finishLogin(email: String, password: String, country: String, remember: Boolean, token: String, gmid: String, ucid: String) {
        val personId = client.personId(token)
        val jwt = client.jwt(token)
        store.jwt = jwt; store.jwtExpiry = System.currentTimeMillis() + JWT_TTL
        val accountId = client.accountId(jwt, personId, country)
        val vehicles = client.vehicles(jwt, accountId, country)
        if (vehicles.isEmpty()) throw IOException("No vehicle linked to this MY Renault account")
        saveSession(Session(
            email = email, password = if (remember) password else "", country = country,
            loginToken = token, gmid = gmid, ucid = ucid, personId = personId, accountId = accountId,
            vehicles = vehicles, vin = vehicles.first().vin,
        ))
        store.snapshot = null; _snapshot.value = null
    }

    fun startDemo() {
        saveSession(Session(
            email = "demo", demo = true, vin = "DEMO",
            vehicles = listOf(Vehicle("DEMO", "XCB1VE", "MEGANE E-TECH", "AB 123 CD")),
        ))
        demoSnapshot().also { store.snapshot = it; _snapshot.value = it }
    }

    fun selectVehicle(vin: String) {
        saveSession(store.session.copy(vin = vin))
        store.snapshot = null; _snapshot.value = null
    }

    fun logout() {
        store.clearAccount()
        pending = null
        _session.value = store.session
        _snapshot.value = null
        _settings.value = store.settings
    }

    private suspend fun jwt(): String = jwtLock.withLock {
        if (store.jwt.isNotBlank() && System.currentTimeMillis() < store.jwtExpiry) return store.jwt
        val s = store.session
        val token = try {
            client.jwt(s.loginToken)
        } catch (e: GigyaException) {
            if (s.password.isBlank()) throw SessionExpiredException("Your Renault session expired, please sign in again")
            val fresh = try {
                client.login(s.email, s.password, s.gmid, s.ucid)
            } catch (e2: GigyaException) {
                throw SessionExpiredException(
                    if (e2.errorCode == 403101) "Renault asks for a new verification code, please sign in again"
                    else "Automatic sign-in failed, please sign in again"
                )
            }
            saveSession(s.copy(loginToken = fresh))
            client.jwt(fresh)
        }
        store.jwt = token; store.jwtExpiry = System.currentTimeMillis() + JWT_TTL
        token
    }

    // ------------------------------------------------------------ data

    private val s get() = store.session
    private fun path(p: String) = p.replace("{vin}", s.vin)
    private suspend fun get(p: String, params: Map<String, String> = emptyMap()) = client.get(jwt(), s.accountId, path(p), s.country, params)
    private suspend fun post(p: String, body: JsonObject) = client.post(jwt(), s.accountId, path(p), s.country, body)
    private val caps get() = Caps(s.vehicle?.modelCode.orEmpty())

    private inline fun <reified T> JsonObject.decode(): T = Store.JSON.decodeFromJsonElement(attributes())

    /** Fetches every status endpoint in parallel; parts that fail keep their previous value. */
    suspend fun refresh(): Snapshot {
        if (s.demo) {
            delay(600)
            val snap = demoSnapshot(_snapshot.value)
            store.snapshot = snap; _snapshot.value = snap
            return snap
        }
        val old = _snapshot.value ?: Snapshot()
        jwt() // fail fast (and once) on auth problems
        val snap = coroutineScope {
            val battery = async { runCatching { get("/kca/car-adapter/v2/cars/{vin}/battery-status").decode<Battery>() } }
            val cockpit = async { runCatching { get("/kca/car-adapter/v1/cars/{vin}/cockpit").decode<Cockpit>() } }
            val location = async { runCatching { get("/kca/car-adapter/v1/cars/{vin}/location").decode<CarLocation>() } }
            val hvac = async { runCatching { get("/kca/car-adapter/v1/cars/{vin}/hvac-status").decode<HvacStatus>() } }
            val soc = async { runCatching { get("/kcm/v1/vehicles/{vin}/ev/soc-levels").decode<SocLevels>() } }
            val b = battery.await()
            Snapshot(
                battery = b.getOrNull() ?: old.battery,
                cockpit = cockpit.await().getOrNull() ?: old.cockpit,
                location = location.await().getOrNull() ?: old.location,
                hvac = hvac.await().getOrNull() ?: old.hvac,
                soc = soc.await().getOrNull() ?: old.soc,
                fetchedAt = System.currentTimeMillis(),
                errors = listOfNotNull(b.exceptionOrNull()?.let { "Battery: ${it.message}" }),
            )
        }
        if (snap.battery == null && snap.errors.isNotEmpty()) throw IOException(snap.errors.first())
        store.snapshot = snap; _snapshot.value = snap
        return snap
    }

    suspend fun charges(days: Int): List<ChargeSession> {
        if (s.demo) { delay(400); return demoCharges() }
        val fmt = DateTimeFormatter.BASIC_ISO_DATE
        val end = LocalDate.now(ZoneOffset.UTC)
        val start = end.minusDays(days.toLong())
        val attrs = get("/kca/car-adapter/v1/cars/{vin}/charges", mapOf("start" to start.format(fmt), "end" to end.format(fmt))).attributes()
        val list = attrs["charges"] as? JsonArray ?: return emptyList()
        return list.map { Store.JSON.decodeFromJsonElement<ChargeSession>(it) }.sortedByDescending { it.chargeStartDate }
    }

    // ------------------------------------------------------------ actions

    private fun action(type: String, attrs: Map<String, Any?>) = buildJsonObject {
        put("data", buildJsonObject {
            put("type", type)
            put("attributes", buildJsonObject {
                attrs.forEach { (k, v) ->
                    when (v) { is String -> put(k, v); is Number -> put(k, v); is Boolean -> put(k, v); else -> {} }
                }
            })
        })
    }

    private suspend fun demoAction(change: (Snapshot) -> Snapshot) {
        delay(900)
        _snapshot.value?.let { change(it) }?.also { store.snapshot = it; _snapshot.value = it }
    }

    suspend fun startHvac(temperature: Double, at: Instant? = null) {
        if (s.demo) return demoAction { it.copy(hvac = it.hvac?.copy(hvacStatus = if (at == null) "on" else "off")) }
        val attrs = mutableMapOf<String, Any?>("action" to "start", "targetTemperature" to temperature)
        if (at != null) attrs["startDateTime"] = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC).format(at)
        post("/kca/car-adapter/v1/cars/{vin}/actions/hvac-start", action("HvacStart", attrs))
    }

    suspend fun stopHvac() {
        if (s.demo) return demoAction { it.copy(hvac = it.hvac?.copy(hvacStatus = "off")) }
        post("/kca/car-adapter/v1/cars/{vin}/actions/hvac-start", action("HvacStart", mapOf("action" to caps.hvacStopAction)))
    }

    suspend fun startCharge() {
        if (s.demo) return demoAction { it.copy(battery = it.battery?.copy(chargingStatus = 1.0, chargingInstantaneousPower = 7.4)) }
        post(caps.chargeStartPath, action("ChargingStart", mapOf("action" to "start")))
    }

    suspend fun stopCharge() {
        if (s.demo) return demoAction { it.copy(battery = it.battery?.copy(chargingStatus = 0.0, chargingInstantaneousPower = 0.0)) }
        val c = caps
        if (c.kcmCharge) post(c.chargeStopPath, action("ChargePauseResume", mapOf("action" to "pause")))
        else post(c.chargeStopPath, action("ChargingStart", mapOf("action" to "stop")))
    }

    suspend fun setSocLevels(min: Int, target: Int) {
        if (s.demo) return demoAction { it.copy(soc = SocLevels(min, target)) }
        post("/kcm/v1/vehicles/{vin}/ev/soc-levels", buildJsonObject { put("socMin", min); put("socTarget", target) })
        _snapshot.value?.copy(soc = SocLevels(min, target))?.also { store.snapshot = it; _snapshot.value = it }
    }

    suspend fun refreshLocation() {
        if (s.demo) return demoAction { it }
        post("/kca/car-adapter/v1/cars/{vin}/actions/refresh-location", buildJsonObject {
            put("data", buildJsonObject { put("type", "RefreshLocation") })
        })
    }

    suspend fun hornOrLights(target: String) {
        if (s.demo) return demoAction { it }
        post("/kca/car-adapter/v1/cars/{vin}/actions/horn-lights", action("HornLights", mapOf("action" to "start", "target" to target)))
    }

    private var demoCharge: ApiScheduleSettings = ApiScheduleSettings("scheduled", listOf(
        ApiProgram(1, true, monday = DaySpec("T22:00Z", 420), tuesday = DaySpec("T22:00Z", 420), wednesday = DaySpec("T22:00Z", 420),
            thursday = DaySpec("T22:00Z", 420), friday = DaySpec("T22:00Z", 420)),
    ))
    private var demoHvac: ApiScheduleSettings = ApiScheduleSettings("scheduled", listOf(
        ApiProgram(1, true, monday = DaySpec(readyAtTime = "T06:30Z"), wednesday = DaySpec(readyAtTime = "T06:30Z"), friday = DaySpec(readyAtTime = "T06:30Z")),
    ))

    suspend fun chargeSettings(): ApiScheduleSettings {
        if (s.demo) { delay(400); return demoCharge }
        return get("/kca/car-adapter/v1/cars/{vin}/charging-settings").decode()
    }

    suspend fun hvacSettings(): ApiScheduleSettings {
        if (s.demo) { delay(400); return demoHvac }
        return get("/kca/car-adapter/v1/cars/{vin}/hvac-settings").decode()
    }

    suspend fun saveChargeSchedules(programs: List<ChargeProgram>) {
        val body = Schedules.chargeToJson(programs)
        if (s.demo) { delay(800); demoCharge = Store.JSON.decodeFromJsonElement(body.attributes()); return }
        post(caps.chargeScheduleSetPath, body)
    }

    suspend fun saveHvacSchedules(programs: List<HvacProgram>) {
        val body = Schedules.hvacToJson(programs)
        if (s.demo) { delay(800); demoHvac = Store.JSON.decodeFromJsonElement(body.attributes()); return }
        post("/kca/car-adapter/v2/cars/{vin}/actions/hvac-schedule", body)
    }

    /** "always_charging" or "schedule_mode". */
    suspend fun setChargeMode(mode: String) {
        if (s.demo) { delay(600); demoCharge = demoCharge.copy(mode = if (mode == "schedule_mode") "scheduled" else "always"); return }
        post("/kca/car-adapter/v1/cars/{vin}/actions/charge-mode", action("ChargeMode", mapOf("action" to mode)))
    }

    // ------------------------------------------------------------ demo data

    private fun demoSnapshot(prev: Snapshot? = null): Snapshot {
        val b = prev?.battery
        val level = ((b?.batteryLevel ?: 64) + if (b?.charging == true) 2 else 0).coerceAtMost(100)
        val now = Instant.now().toString()
        return Snapshot(
            battery = Battery(now, level, (level * 4.3).toInt(), level * 0.6, 18.0, 1,
                b?.chargingStatus ?: 1.0, ((100 - level) * 2.4).toInt(), if (b?.charging != false) 7.4 else 0.0),
            cockpit = Cockpit(18342.0 + Random.nextInt(0, 3)),
            location = CarLocation(45.4642, 9.19, now),
            hvac = prev?.hvac ?: HvacStatus("off", 9.0, null, null, now),
            soc = prev?.soc ?: SocLevels(15, 80),
            fetchedAt = System.currentTimeMillis(),
        )
    }

    private fun demoCharges(): List<ChargeSession> {
        val today = LocalDate.now()
        return (0 until 9).map { i ->
            val d = today.minusDays(i * 3L + 1)
            val start = 20 + (i * 7) % 30
            val end = minOf(100, start + 35 + (i * 11) % 30)
            ChargeSession("${d}T22:${10 + i}:00Z", "${d.plusDays(1)}T04:${20 + i}:00Z", 370.0 + i * 5,
                start, end, (end - start) * 0.6, "ok", if (i % 4 == 0) 90.0 else 7.2)
        }
    }

    companion object {
        private const val JWT_TTL = 13 * 60 * 1000L
        @Volatile private var instance: Repository? = null
        fun get(context: Context): Repository =
            instance ?: synchronized(this) { instance ?: Repository(context.applicationContext).also { instance = it } }
    }
}
