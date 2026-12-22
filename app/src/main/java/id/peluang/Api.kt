package id.peluang

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

fun json(vararg fields: Pair<String, Any?>) = JSONObject().apply {
    fields.forEach { (key, value) -> put(key, value ?: JSONObject.NULL) }
}

fun JSONObject.text(key: String) = if (isNull(key)) "" else getString(key)
private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
fun JSONObject.rows(key: String) = optJSONArray(key)?.objects().orEmpty()

class ApiFailure(val status: Int, message: String) : IOException(message)

private fun failure(status: Int, body: String, retryAfter: Long?): ApiFailure {
    val detail = try { JSONObject(body).opt("detail") } catch (_: JSONException) { null }
    val message = when {
        detail == "Conversation expired" -> "Sesi obrolan berakhir. Pilih Percakapan baru untuk memulai lagi."
        detail == "Incorrect current password" -> "Kata sandi lama salah."
        detail == "Username already exists" -> "Nama pengguna sudah terdaftar."
        detail == "Invalid request origin" -> "Alamat server tidak sesuai dengan konfigurasi server."
        detail == "Demo not ready" -> "Data demo belum disiapkan oleh administrator."
        detail == "Slot overlaps another slot" -> "Jadwal bertumpuk dengan slot lain."
        detail == "Rental has not started" -> "Sewa belum dimulai. Perbarui pesanan setelah waktu mulai."
        detail == "Rental already returned" -> "Aset sudah dikembalikan. Perbarui pesanan."
        detail == "Resolve the open incident first" -> "Selesaikan insiden yang masih terbuka terlebih dahulu."
        status == 429 && retryAfter != null -> "Terlalu banyak permintaan. Coba lagi dalam $retryAfter detik."
        status == 429 -> "Terlalu banyak permintaan. Tunggu sebentar lalu coba lagi."
        status >= 500 -> "Layanan tidak tersedia ($status). Coba lagi nanti."
        detail is JSONArray -> detail.objects().joinToString("\n") { error ->
            val key = error.optJSONArray("loc")?.let { it.optString(it.length() - 1) }
            "${key ?: "Isian"}: ${error.text("msg")}"
        }
        detail is JSONObject && detail.has("missing") -> "Belum lengkap: ${detail.getJSONArray("missing").join(", ")}" 
        detail is String -> detail
        else -> "Permintaan ditolak ($status). Periksa data lalu coba lagi."
    }
    return ApiFailure(status, message)
}

private class SessionCookies : CookieJar {
    @Volatile private var session: Cookie? = null

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookies.lastOrNull { it.name == "peluang_session" }?.let { session = it }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = listOfNotNull(
        session?.takeIf { it.expiresAt > System.currentTimeMillis() && it.matches(url) }
    )
}

class Api(address: String, transport: OkHttpClient = defaultClient) {
    private val base: HttpUrl
    private val origin: String
    private val client = transport.newBuilder().cookieJar(SessionCookies())
        .followRedirects(false).retryOnConnectionFailure(false).readTimeout(90, TimeUnit.SECONDS).build()

    init {
        val url = address.trim().toHttpUrlOrNull()
        require(url != null && url.isHttps && url.username.isEmpty() && url.password.isEmpty() &&
            url.query == null && url.fragment == null && url.encodedPath in listOf("/", "/api/v1", "/api/v1/")) {
            "Gunakan https://alamat-server:port tanpa nama pengguna atau parameter."
        }
        base = url.newBuilder().encodedPath("/api/v1/").build()
        origin = url.newBuilder().encodedPath("/").build().toString().removeSuffix("/")
    }

    suspend fun get(path: String) = JSONObject(call("GET", path))
    suspend fun list(path: String) = JSONArray(call("GET", path)).objects()
    suspend fun post(path: String, body: JSONObject = json()) = JSONObject(call("POST", path, body))
    suspend fun put(path: String, body: JSONObject = json()) = JSONObject(call("PUT", path, body))
    suspend fun patch(path: String, body: JSONObject = json()) = JSONObject(call("PATCH", path, body))
    suspend fun delete(path: String) { call("DELETE", path) }

    // The server scopes keys by buyer. A proposal ID denotes one immutable version.
    suspend fun confirm(proposalId: Long) = JSONObject(call(
        "POST", "proposals/$proposalId/confirm", json(), "android-proposal-$proposalId"
    ))

    private suspend fun call(method: String, path: String, body: JSONObject? = null, key: String? = null) =
        withContext(Dispatchers.IO) {
            val target = base.resolve(path)
            require(target != null && target.toString().startsWith(base.toString())) { "Jalur API tidak valid." }
            val request = Request.Builder().url(target).method(method, body?.toString()?.toRequestBody(mediaType))
            if (method != "GET") request.header("Origin", origin).header("X-Requested-With", "XMLHttpRequest")
            if (key != null) request.header("Idempotency-Key", key)
            client.newCall(request.build()).execute().use { response ->
                val content = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw failure(response.code, content, response.header("Retry-After")?.toLongOrNull())
                if (response.code == 204) "{}" else content
            }
        }

    private companion object {
        val defaultClient = OkHttpClient()
        val mediaType = "application/json; charset=utf-8".toMediaType()
    }
}
