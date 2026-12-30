package id.peluang

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLException

enum class Page(val title: String) {
    Login("PeluangAI"), Menu("Menu"), Requests("Kebutuhan"), CreateRequest("Kebutuhan"), Opportunities("Peluang"),
    Proposals("Pembagian"), Orders("Pesanan dan tugas"), Assistant("Asisten AI"),
    Profiles("Profil dan slot"), Assets("Aset"), Account("Akun")
}

class AppModel(
    val serverOrigin: String = BuildConfig.PUBLIC_ORIGIN,
    private val connect: (String) -> Api = { Api(it) },
) : ViewModel() {
    var page by mutableStateOf(Page.Login)
        private set
    var username by mutableStateOf("")
        private set
    var isAdmin by mutableStateOf(false)
        private set
    var isDemo by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf("")
        private set
    var revision by mutableIntStateOf(0)
        private set
    var copyRequest by mutableStateOf<JSONObject?>(null)
    private var session: Api? = null

    var targetId: Long? = null
        private set

    fun open(target: Page, id: Long? = null) {
        targetId = id
        page = target
        message = ""
    }

    fun newRequest(request: JSONObject) {
        copyRequest = request
        open(Page.Requests)
    }

    fun refresh() {
        message = ""
        revision++
    }

    fun login(address: String, name: String, password: String, rememberServer: (String) -> Unit) =
        startSession(address, rememberServer, demo = false) { api ->
            api.post("auth/login", json("username" to name.trim(), "password" to password))
        }

    fun enterDemo(address: String, account: String, rememberServer: (String) -> Unit) =
        startSession(address, rememberServer, demo = true) { api ->
            try {
                api.post("auth/guest", json("username" to account))
            } catch (error: ApiFailure) {
                if (error.status != 404) throw error
                throw IllegalArgumentException("Mode demo tidak aktif di server ini.")
            }
        }

    private fun startSession(
        address: String, rememberServer: (String) -> Unit, demo: Boolean, authenticate: suspend (Api) -> Unit,
    ) {
        if (busy) return
        message = ""
        viewModelScope.launch {
            handle {
                val api = connect(serverOrigin.ifEmpty { address })
                require(api.get("ready").getBoolean("ready")) { "Server belum siap." }
                authenticate(api)
                val user = api.get("auth/me")
                username = user.getString("username")
                isAdmin = user.getBoolean("is_admin")
                isDemo = demo
                session = api
                if (serverOrigin.isEmpty()) rememberServer(address.trim())
                open(Page.Menu)
            }
        }
    }

    private fun clearSession() {
        session = null
        username = ""
        isAdmin = false
        isDemo = false
        copyRequest = null
        open(Page.Login)
    }

    fun logout() = submit("Anda sudah keluar.", refresh = false) { api ->
        try {
            api.post("auth/logout")
        } catch (error: IOException) {
            if (error !is ApiFailure || error.status != 401) {
                throw IllegalArgumentException("Anda keluar di perangkat ini. Pencabutan sesi di server belum terkonfirmasi.")
            }
        } finally {
            clearSession()
        }
    }

    fun changePassword(current: String, replacement: String) = submit(
        "Kata sandi diperbarui. Masuk kembali.", refresh = false
    ) { api ->
        require(replacement.length >= 12) { "Gunakan minimal 12 karakter untuk sandi baru." }
        require(current != replacement) { "Gunakan sandi yang berbeda." }
        api.post("auth/password", json("current_password" to current, "new_password" to replacement))
        clearSession()
    }

    suspend fun load(block: suspend (Api) -> Unit) {
        val api = session ?: return
        handle { block(api) }
    }

    fun submit(message: String = "", refresh: Boolean = true, block: suspend (Api) -> Unit) {
        if (busy) return
        this.message = ""
        viewModelScope.launch {
            load { api ->
                block(api)
                this@AppModel.message = message
                if (refresh) revision++
            }
        }
    }

    private suspend fun handle(block: suspend () -> Unit) {
        busy = true
        try {
            block()
        } catch (error: ApiFailure) {
            if (error.status == 401) {
                val login = page == Page.Login
                clearSession()
                message = if (login) "Nama pengguna atau kata sandi salah." else "Sesi berakhir. Masuk kembali."
            } else message = error.message.orEmpty()
        } catch (_: SSLException) {
            message = "Koneksi HTTPS gagal. Periksa alamat dan sertifikat server."
        } catch (_: SocketTimeoutException) {
            message = "Server terlalu lama merespons. Perbarui data sebelum mencoba lagi."
        } catch (_: IOException) {
            message = "Server tidak terjangkau. Periksa alamat dan koneksi jaringan."
        } catch (_: JSONException) {
            message = "Respons server tidak sesuai. Periksa versi API."
        } catch (error: IllegalArgumentException) {
            message = error.message ?: "Periksa kembali isian."
        } finally {
            busy = false
        }
    }
}
