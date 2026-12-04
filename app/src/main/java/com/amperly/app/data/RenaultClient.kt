package com.amperly.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Talks to Renault's own servers only:
 *  - Gigya (SAP Customer Data Cloud), Renault's login provider: accounts.eu1.gigya.com
 *  - Kamereon, Renault's connected-car API: api-wired-prod-1-euw1.wrd-aws.com
 *
 * The API keys below are the public ones shipped in Renault's own app (also used by the
 * open-source renault-api library). Any request to another host is refused by [HostGuard].
 */
object RenaultConfig {
    const val GIGYA_URL = "https://accounts.eu1.gigya.com"
    const val GIGYA_KEY = "3_VgdkgtIRH3AdHvJm-cjV2ug2EFE0lxt0IJzMC4MFqZjFpn_GYFXVdNZ19L7wZX0N"
    const val KAMEREON_URL = "https://api-wired-prod-1-euw1.wrd-aws.com"
    const val KAMEREON_KEY = "YjkKtHmGfaceeuExUDKGxrLZGGvtVS0J"
    val ALLOWED_HOSTS = setOf("accounts.eu1.gigya.com", "api-wired-prod-1-euw1.wrd-aws.com")
}

class ApiException(message: String, val code: String? = null, val httpStatus: Int = 0) : IOException(message)

/** Gigya error (errorCode != 0). 403101 = two-factor authentication pending (regToken set). */
class GigyaException(val errorCode: Int, message: String, val regToken: String? = null) : IOException(message)

/** Refuses any request that is not HTTPS to one of Renault's hosts. */
private object HostGuard : Interceptor {
    override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
        val url = chain.request().url
        if (!url.isHttps || url.host !in RenaultConfig.ALLOWED_HOSTS) {
            throw IOException("Blocked request to ${url.host}: only Renault servers are allowed")
        }
        return chain.proceed(chain.request())
    }
}

class RenaultClient {
    private val http = OkHttpClient.Builder()
        .addInterceptor(HostGuard)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    private val json = Store.JSON

    // ---------------------------------------------------------------- Gigya

    private suspend fun gigya(req: Request): JsonObject = withContext(Dispatchers.IO) {
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                ?: throw ApiException("Login server error (HTTP ${resp.code})", httpStatus = resp.code)
            val code = obj["errorCode"]?.jsonPrimitive?.intOrNull ?: 0
            if (code != 0) {
                val msg = obj.str("errorDetails") ?: obj.str("errorMessage") ?: "Login error $code"
                throw GigyaException(code, msg, obj.str("regToken"))
            }
            obj
        }
    }

    private fun cookieHeader(gmid: String, ucid: String): String? =
        listOfNotNull(gmid.takeIf { it.isNotBlank() }?.let { "gmid=$it" }, ucid.takeIf { it.isNotBlank() }?.let { "ucid=$it" })
            .joinToString("; ").ifBlank { null }

    private fun gigyaPost(method: String, fields: Map<String, String>, cookies: String? = null): Request {
        val body = FormBody.Builder().apply {
            add("ApiKey", RenaultConfig.GIGYA_KEY)
            fields.forEach { (k, v) -> add(k, v) }
        }.build()
        return Request.Builder().url("${RenaultConfig.GIGYA_URL}/$method").post(body)
            .apply { cookies?.let { header("Cookie", it) } }.build()
    }

    private fun gigyaGet(method: String, params: Map<String, String>, cookies: String?): Request {
        val url = "${RenaultConfig.GIGYA_URL}/$method".toHttpUrl().newBuilder().apply {
            addQueryParameter("APIKey", RenaultConfig.GIGYA_KEY)
            params.forEach { (k, v) -> addQueryParameter(k, v) }
        }.build()
        return Request.Builder().url(url).get().apply { cookies?.let { header("Cookie", it) } }.build()
    }

    /** Returns the Gigya login token. Throws [GigyaException] 403101 when 2FA is required. */
    suspend fun login(email: String, password: String, gmid: String, ucid: String): String {
        val obj = gigya(gigyaPost("accounts.login", mapOf("loginID" to email, "password" to password), cookieHeader(gmid, ucid)))
        return obj["sessionInfo"]?.jsonObject?.str("cookieValue") ?: throw ApiException("Login response without token")
    }

    suspend fun personId(loginToken: String): String {
        val obj = gigya(gigyaPost("accounts.getAccountInfo", mapOf("login_token" to loginToken)))
        return obj["data"]?.jsonObject?.str("personId") ?: throw ApiException("Account has no Renault person id")
    }

    /** JWT valid for 15 minutes, used for every Kamereon call. */
    suspend fun jwt(loginToken: String): String {
        val obj = gigya(gigyaPost("accounts.getJWT", mapOf(
            "login_token" to loginToken,
            "fields" to "data.personId,data.gigyaDataCenter",
            "expiration" to "900",
        )))
        return obj.str("id_token") ?: throw ApiException("No JWT in response")
    }

    /** Device identifiers (gmid/ucid cookies) needed for 2FA and "remember this device". */
    suspend fun deviceIds(): Pair<String, String> = withContext(Dispatchers.IO) {
        val url = "${RenaultConfig.GIGYA_URL}/accounts.webSdkBootstrap".toHttpUrl().newBuilder()
            .addQueryParameter("APIKey", RenaultConfig.GIGYA_KEY).build()
        http.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
            if (!resp.isSuccessful) throw ApiException("Device registration failed (HTTP ${resp.code})")
            var gmid = ""; var ucid = ""
            resp.headers("Set-Cookie").forEach { c ->
                val kv = c.substringBefore(';')
                val name = kv.substringBefore('=').trim()
                val value = kv.substringAfter('=', "").trim()
                if (name == "gmid") gmid = value
                if (name == "ucid") ucid = value
            }
            gmid to ucid
        }
    }

    data class TfaEmail(val id: String, val obfuscated: String)

    suspend fun tfaInit(regToken: String, gmid: String, ucid: String): String {
        val obj = gigya(gigyaGet("accounts.tfa.initTFA", mapOf(
            "regToken" to regToken, "provider" to "gigyaEmail", "mode" to "verify", "gmid" to gmid, "ucid" to ucid,
        ), cookieHeader(gmid, ucid)))
        return obj.str("gigyaAssertion") ?: throw ApiException("2FA init failed")
    }

    suspend fun tfaEmails(assertion: String, gmid: String, ucid: String): List<TfaEmail> {
        val obj = gigya(gigyaGet("accounts.tfa.email.getEmails", mapOf("gigyaAssertion" to assertion), cookieHeader(gmid, ucid)))
        return (obj["emails"] as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e.jsonObject
            o.str("id")?.let { TfaEmail(it, o.str("obfuscated") ?: "your e-mail") }
        }
    }

    suspend fun tfaSendCode(assertion: String, emailId: String, gmid: String, ucid: String): String {
        val obj = gigya(gigyaGet("accounts.tfa.email.sendVerificationCode", mapOf(
            "gigyaAssertion" to assertion, "emailID" to emailId, "lang" to "en",
        ), cookieHeader(gmid, ucid)))
        return obj.str("phvToken") ?: throw ApiException("Could not send the verification code")
    }

    suspend fun tfaComplete(assertion: String, phvToken: String, code: String, regToken: String, gmid: String, ucid: String) {
        val cookies = cookieHeader(gmid, ucid)
        val obj = gigya(gigyaGet("accounts.tfa.email.completeVerification", mapOf(
            "gigyaAssertion" to assertion, "phvToken" to phvToken, "code" to code,
        ), cookies))
        val providerAssertion = obj.str("providerAssertion") ?: throw ApiException("Verification failed")
        gigya(gigyaGet("accounts.tfa.finalizeTFA", mapOf(
            "gigyaAssertion" to assertion, "providerAssertion" to providerAssertion,
            "regToken" to regToken, "tempDevice" to "false",
        ), cookies))
    }

    // ---------------------------------------------------------------- Kamereon

    private val jsonApi = "application/vnd.api+json".toMediaType()

    private suspend fun kamereon(method: String, url: HttpUrl, jwt: String, body: JsonElement? = null): JsonObject =
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url(url)
                .header("apikey", RenaultConfig.KAMEREON_KEY)
                .header("x-gigya-id_token", jwt)
                .header("Content-Type", jsonApi.toString())
                .method(method, body?.toString()?.toRequestBody(jsonApi))
                .build()
            http.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty().trim()
                val element = runCatching { json.parseToJsonElement(text) }.getOrNull()
                val obj = when (element) {
                    is JsonObject -> element
                    is JsonArray -> JsonObject(mapOf("data" to element))
                    else -> if (resp.isSuccessful) JsonObject(emptyMap()) else
                        throw ApiException("Renault server error (HTTP ${resp.code})", httpStatus = resp.code)
                }
                (obj["errors"] as? JsonArray)?.firstOrNull()?.jsonObject?.let { e ->
                    val code = e.str("errorCode")
                    throw ApiException(friendlyError(code, e.str("errorMessage") ?: e.str("errorDetail")), code, resp.code)
                }
                if (!resp.isSuccessful) {
                    val msg = obj.str("message") ?: obj.str("errorMessage") ?: "HTTP ${resp.code}"
                    throw ApiException(friendlyError(null, msg), httpStatus = resp.code)
                }
                obj
            }
        }

    private fun friendlyError(code: String?, message: String?): String = when {
        code == "err.func.wired.forbidden" || code == "err.func.wired.notFound" || code == "err.func.wired.not-found" ->
            "Not available for this vehicle"
        code == "err.func.wired.low.battery.level" -> "Battery level too low"
        code == "409001" -> "A charge mode change is already in progress"
        code?.startsWith("err.func.wired.invalid") == true -> "The car rejected the request ($code)"
        else -> message ?: code ?: "Unknown error"
    }

    private fun url(path: String, params: Map<String, String>): HttpUrl =
        "${RenaultConfig.KAMEREON_URL}$path".toHttpUrl().newBuilder()
            .apply { params.forEach { (k, v) -> addQueryParameter(k, v) } }.build()

    /** Returns the MYRENAULT account id of the person. */
    suspend fun accountId(jwt: String, personId: String, country: String): String {
        val obj = kamereon("GET", url("/commerce/v1/persons/$personId", mapOf("country" to country)), jwt)
        val accounts = (obj["accounts"] as? JsonArray).orEmpty().map { it.jsonObject }
        val acc = accounts.firstOrNull { it.str("accountType") == "MYRENAULT" && it.str("accountStatus") != "INACTIVE" }
            ?: accounts.firstOrNull { it.str("accountType") == "MYRENAULT" }
            ?: throw ApiException("No MY Renault account found for this login")
        return acc.str("accountId")!!
    }

    suspend fun vehicles(jwt: String, accountId: String, country: String): List<Vehicle> {
        val obj = kamereon("GET", url("/commerce/v1/accounts/$accountId/vehicles", mapOf("country" to country)), jwt)
        return (obj["vehicleLinks"] as? JsonArray).orEmpty().mapNotNull { link ->
            val l = link.jsonObject
            val vin = l.str("vin") ?: return@mapNotNull null
            val d = l["vehicleDetails"] as? JsonObject
            val model = d?.get("model") as? JsonObject
            Vehicle(
                vin = vin,
                modelCode = model?.str("code").orEmpty(),
                modelLabel = model?.str("label").orEmpty(),
                plate = d?.str("registrationNumber").orEmpty(),
            )
        }
    }

    /** GET on an account-relative Kamereon endpoint (e.g. "/kca/car-adapter/v2/cars/{vin}/battery-status"). */
    suspend fun get(jwt: String, accountId: String, path: String, country: String, params: Map<String, String> = emptyMap()): JsonObject =
        kamereon("GET", url("/commerce/v1/accounts/$accountId/kamereon$path", params + ("country" to country)), jwt)

    suspend fun post(jwt: String, accountId: String, path: String, country: String, body: JsonElement): JsonObject =
        kamereon("POST", url("/commerce/v1/accounts/$accountId/kamereon$path", mapOf("country" to country)), jwt, body)
}

internal fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

/** data.attributes of a JSON:API Kamereon response (or the object itself for kcm raw responses). */
internal fun JsonObject.attributes(): JsonObject =
    (this["data"] as? JsonObject)?.get("attributes") as? JsonObject ?: this
