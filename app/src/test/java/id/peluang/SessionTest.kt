package id.peluang

import androidx.compose.ui.platform.LocalView
import androidx.core.view.drawToBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h740dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SessionTest {
    @get:Rule val ui = createComposeRule()
    private val server = MockWebServer()
    private lateinit var client: OkHttpClient
    private val origin get() = server.url("/").toString().trimEnd('/')

    @Before fun setup() {
        val cert = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
        val tls = HandshakeCertificates.Builder().heldCertificate(cert).addTrustedCertificate(cert.certificate).build()
        server.useHttps(tls.sslSocketFactory(), false)
        server.start()
        client = OkHttpClient.Builder().sslSocketFactory(tls.sslSocketFactory(), tls.trustManager).build()
    }

    @After fun close() = server.shutdown()

    @Test fun rejectsInsecureOrAmbiguousServer() {
        listOf("http://localhost", "https://name:pass@host", "https://host/other", "https://host?token=x").forEach {
            assertThrows(IllegalArgumentException::class.java) { Api(it) }
        }
    }

    @Test fun wibDoesNotDependOnPhoneTimeZone() {
        assertEquals("2027-01-01 01:05", wib("2026-12-31T18:05:00Z"))
        assertEquals("2026-12-31T18:05:00Z", instant("2027-01-01 01:05"))
        assertThrows(IllegalArgumentException::class.java) { instant("2027-02-29 17:00") }
        assertEquals("Rp100.000.000.000", rupiah(100_000_000_000L))
    }

    @Test fun sessionBoundToOneClientAndConfirmationSurvivesRetry() = runBlocking {
        server.enqueue(MockResponse().addHeader("Set-Cookie", "peluang_session=demo; Secure; HttpOnly; Path=/").setBody("{}"))
        repeat(2) { server.enqueue(MockResponse().setBody("""{"order_id":12}""")) }
        server.enqueue(MockResponse().setResponseCode(401))
        val api = Api(origin + "/api/v1/", client)
        api.post("auth/login", json("username" to "buyer", "password" to "test"))
        val login = server.takeRequest()
        assertEquals("/api/v1/auth/login", login.path)
        assertEquals(origin, login.getHeader("Origin"))
        assertEquals("XMLHttpRequest", login.getHeader("X-Requested-With"))
        assertEquals(12L, api.confirm(34).getLong("order_id"))
        api.confirm(34)
        val confirm = server.takeRequest()
        assertEquals("peluang_session=demo", confirm.getHeader("Cookie"))
        assertFalse(confirm.getHeader("Idempotency-Key").isNullOrBlank())
        assertEquals(confirm.getHeader("Idempotency-Key"), server.takeRequest().getHeader("Idempotency-Key"))
        try {
            Api(origin, client).get("auth/me")
            fail("Missing authentication failure")
        } catch (e: ApiFailure) { assertEquals(401, e.status) }
        assertNull(server.takeRequest().getHeader("Cookie"))
    }

    @Test fun loginLimitShowsDelayFromServer() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "37"))
        try {
            Api(origin, client).post("auth/login")
            fail("Expected throttling")
        } catch (e: ApiFailure) {
            assertEquals(429, e.status)
            assertTrue(e.message.orEmpty().contains("37 detik"))
        }
    }

    private fun awaitText(text: String) {
        ui.waitUntil(15000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun tap(text: String) {
        awaitText(text)
        ui.onNodeWithText(text).performScrollTo().performClick()
    }

    private fun overview() {
        server.enqueue(MockResponse().setBody("""{"alerts":[],"impact":[]}"""))
    }

    private fun capture(name: String, view: android.view.View) {
        val directory = System.getenv("PELUANG_SCREENSHOTS") ?: return
        val bitmap = ui.runOnIdle { view.drawToBitmap() }
        java.io.File(directory, "$name.png").outputStream().use {
            check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun urgentTaskOpensCorrectOrderAndReportDistinguishesRecoveredWork() {
        server.enqueue(MockResponse().setBody("""{"ready":true}"""))
        server.enqueue(MockResponse().setBody("{}"))
        server.enqueue(MockResponse().setBody("""{"username":"member","is_admin":false}"""))
        server.enqueue(MockResponse().setBody("""{"alerts":[{"kind":"incident","id":12,"due":"2030-01-01T01:00:00Z"}],
            "impact":[{"role":"buyer","quantity":500,"recovered":100,"unit":"kotak","providers":3,"value_idr":4250000,"on_time":400,"timed":500}]}"""))
        val model = AppModel(serverOrigin = origin) { Api(it, client) }
        lateinit var view: android.view.View
        ui.setContent {
            view = LocalView.current
            Peluang(model)
        }
        ui.waitForIdle()
        capture("welcome", view)
        ui.runOnIdle { model.login(origin, "member", "example") {} }
        awaitText("Laporan pemenuhan")
        capture("overview", view)
        tap("Laporan pemenuhan")
        awaitText("100 kotak")
        awaitText("Rp4.250.000")
        server.enqueue(MockResponse().setBody(rental(owner = true)))
        tap("Tinjau insiden · #12")
        awaitText("Pengembalian belum tercatat.")
        repeat(4) { server.takeRequest() }
        assertEquals("/api/v1/orders/12", server.takeRequest().path)
    }

    private fun enter(page: Page, records: String) {
        server.enqueue(MockResponse().setBody("""{"ready":true}"""))
        server.enqueue(MockResponse().setBody("{}"))
        server.enqueue(MockResponse().setBody("""{"username":"member","is_admin":false}"""))
        overview()
        server.enqueue(MockResponse().setBody(records))
        val model = AppModel(serverOrigin = "") { Api(it, client) }
        ui.setContent { Peluang(model) }
        ui.runOnIdle { model.login(origin, "member", "example") {} }
        awaitText("Laporan pemenuhan")
        tap(page.title)
        ui.waitUntil(15000) {
            ui.onAllNodesWithText("Perbarui").fetchSemanticsNodes().isNotEmpty() && server.requestCount >= 5 && !model.busy
        }
        repeat(5) { server.takeRequest() }
    }

    @Test fun guidedBudgetRecalculatesAfterReturningToQuantityWithoutSaving() {
        enter(Page.Requests, "[]")
        tap("Buat permintaan")
        tap("Nasi ayam")
        tap("Lanjut")
        tap("Bandung")
        tap("Lanjut")
        ui.onNodeWithText("Jumlah").performTextReplacement("400")
        tap("Lanjut")
        tap("Rp5.000.000")
        awaitText("Batas per kotak: Rp12.500")
        ui.onNodeWithContentDescription("Kembali").performClick()
        awaitText("400 kotak")
        ui.onNodeWithText("Jumlah").performTextReplacement("250")
        tap("Lanjut")
        awaitText("Batas per kotak: Rp20.000")
        assertEquals(5, server.requestCount)
    }

    @Test fun previewCanRetryAndRequiresExplicitSaveWithCorrections() {
        enter(Page.Requests, "[]")
        tap("Buat draf dengan AI")
        val input = "300 kotak nasi untuk Bandung, tidak boleh dibagi"
        ui.onNodeWithText("Pesan kebutuhan").performTextInput(input)
        server.enqueue(MockResponse().setBody("""{"status":"unavailable","draft":null,"explanation":"Coba nanti","can_retry":true}"""))
        tap("Susun draf dengan AI")
        awaitText("Coba nanti")
        ui.onNodeWithText(input).assertExists()
        val draft = """{"category":"Katering","unit":"kotak","quantity":300,"splittable":false,"starts_at":"2030-01-12T01:00:00Z"}"""
        server.enqueue(MockResponse().setBody("""{"status":"ok","draft":$draft,"questions":["Berapa anggarannya?"],"can_retry":false}"""))
        tap("Susun draf dengan AI")
        awaitText("Hasil pembacaan")
        ui.onNodeWithText("Simpan draf").assertDoesNotExist()
        tap("Periksa dan lengkapi draf")
        awaitText("Berapa anggarannya?")
        ui.onNodeWithText("2030-01-12 08:00").assertExists()
        repeat(2) {
            val request = server.takeRequest()
            assertEquals("/api/v1/agent/extract", request.path)
            val sent = JSONObject(request.body.readUtf8())
            assertEquals(input, sent.getString("message"))
            assertTrue(sent.getBoolean("use_ai"))
        }
        assertEquals(7, server.requestCount)
        ui.onNodeWithText("Jumlah").performTextReplacement("240")
        val saved = JSONObject(draft).put("id", 43).put("status", "draft").put("quantity", 240)
        server.enqueue(MockResponse().setBody(saved.toString()))
        server.enqueue(MockResponse().setBody("[$saved]"))
        tap("Simpan draf")
        awaitText("Permintaan #43 · Draf")
        val post = server.takeRequest()
        assertEquals("/api/v1/requests", post.path)
        val body = JSONObject(post.body.readUtf8())
        assertEquals(240, body.getInt("quantity"))
        assertFalse(body.getBoolean("splittable"))
        assertTrue(body.isNull("budget_idr"))
        assertFalse(body.has("message"))
        ui.onNodeWithText("Terbitkan permintaan").assertIsNotEnabled()
    }

    @Test fun onlyActualToolStepsAreDisplayedWithoutSubmittingAProposal() {
        val row = """{"id":4,"status":"published","unit":"kotak","quantity":300,"splittable":true}"""
        enter(Page.Requests, "[$row]")
        server.enqueue(MockResponse().setBody(row))
        tap("Tinjau permintaan")
        server.enqueue(MockResponse().setBody("""{"status":"ok","operation_id":"op-123","action":"no_candidates",
            "steps":[{"tool":"search_candidates","result":"ok","alternative":false,"duration_ms":23}],
            "candidates":[],"explanation":"Belum ada mitra.","questions":[]}"""))
        tap("Analisis kebutuhan")
        awaitText("Pencarian mitra · Berhasil · 23 ms")
        ui.onNodeWithText("Belum ada mitra.").assertExists()
        assertEquals("/api/v1/requests/4", server.takeRequest().path)
        val turn = server.takeRequest()
        assertEquals("/api/v1/agent/turn", turn.path)
        assertEquals(4, JSONObject(turn.body.readUtf8()).getInt("request_id"))
        assertEquals(7, server.requestCount)
    }

    private fun rental(owner: Boolean, returned: Boolean = false) = """
        {"id":12,"status":"completed","request_id":8,"proposal_id":23,"version":1,
         "category":"Tenda","region":"Bandung","unit":"hari","is_owner":$owner,"owner_id":4,
         "starts_at":"2021-01-01T00:00:00Z","ends_at":"2021-01-02T00:00:00Z",
         "tasks":[{"id":3,"status":"accepted","provider_id":2,"slot_id":5,"original_quantity":1,
                   "quantity":1,"released":0,"has_open_incident":false,
                   "returned_at":${if (returned) "\"2021-01-02T00:00:00Z\"" else "null"}}]}
    """.trimIndent()

    @Test fun rentalNeedsSeparateProviderConfirmationAfterAcceptance() {
        val order = rental(owner = false)
        enter(Page.Orders, "[$order]")
        server.enqueue(MockResponse().setBody(order))
        tap("Lihat pesanan #12")
        tap("Catat pengembalian")
        ui.onNodeWithText("Batal").performClick()
        assertEquals(6, server.requestCount)
        fun confirm() {
            tap("Catat pengembalian")
            ui.onNode(hasText("Catat pengembalian") and hasAnyAncestor(isDialog())).performClick()
        }
        server.enqueue(MockResponse().setResponseCode(409).setBody("""{"detail":"Rental has not started"}"""))
        confirm()
        awaitText("Sewa belum dimulai. Perbarui pesanan setelah waktu mulai.")
        ui.onNodeWithText("Pengembalian belum tercatat.").assertExists()
        server.enqueue(MockResponse().setBody(rental(owner = false, returned = true)))
        confirm()
        awaitText("Dikembalikan 2021-01-02 07:00 WIB")
        ui.onNodeWithText("Catat pengembalian").assertDoesNotExist()
        assertEquals("/api/v1/orders/12", server.takeRequest().path)
        repeat(2) {
            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/api/v1/tasks/3/return", request.path)
        }
    }

    @Test fun requesterCanSeeOutstandingRentalButCannotReturnIt() {
        val order = rental(owner = true)
        enter(Page.Orders, "[$order]")
        server.enqueue(MockResponse().setBody(order))
        tap("Lihat pesanan #12")
        awaitText("Pengembalian belum tercatat.")
        ui.onNodeWithText("Catat pengembalian").assertDoesNotExist()
    }

    @Test fun calendarKeepsWibDayAndDoesNotCommitOnCancel() {
        val initial = "2030-01-01 00:05"
        var committed: String? = null
        ui.setContent { PeluangTheme { TimeField("Mulai", initial) { committed = it } } }
        fun pickDate() {
            ui.onNodeWithContentDescription("Pilih tanggal dan jam: Mulai").performClick()
            ui.onNodeWithText("Lanjut").performClick()
        }
        pickDate()
        ui.onNodeWithText("Kembali").performClick()
        ui.onNodeWithText("Batal").performClick()
        ui.runOnIdle { assertNull(committed) }
        pickDate()
        ui.onNodeWithText("Pilih").performClick()
        ui.runOnIdle { assertEquals(initial, committed) }
    }

    @Test fun switchingAssistantTabsPreservesDraftWithoutSendingIt() {
        server.enqueue(MockResponse().setBody("""{"ready":true}"""))
        server.enqueue(MockResponse().setBody("{}"))
        server.enqueue(MockResponse().setBody("""{"username":"member","is_admin":false}"""))
        overview()
        val model = AppModel(serverOrigin = origin) { Api(it, client) }
        ui.setContent { Peluang(model) }
        ui.runOnIdle { model.login(origin, "member", "example") {} }
        awaitText("Laporan pemenuhan")
        tap("Tanya Asisten AI")
        val draft = "Bagaimana menghitung anggaran?"
        ui.onNodeWithText("Pesan Anda").performTextInput(draft)
        server.enqueue(MockResponse().setBody("[]"))
        tap("Cek kebutuhan")
        awaitText("Buka kebutuhan")
        tap("Tanya asisten")
        ui.onNodeWithText(draft).assertExists()
        repeat(4) { server.takeRequest() }
        assertEquals("/api/v1/requests", server.takeRequest().path)
        assertEquals(5, server.requestCount)
    }

    @Test fun selectingDemoProfilesNeverSendsCredentials() {
        val guest = """{"username":"panitia","is_admin":false}"""
        server.enqueue(MockResponse().setBody("""{"ready":true}"""))
        server.enqueue(MockResponse().addHeader("Set-Cookie", "peluang_session=demo.test; Secure; HttpOnly; Path=/").setBody(guest))
        server.enqueue(MockResponse().setBody(guest))
        overview()
        server.enqueue(MockResponse().setResponseCode(204))
        val model = AppModel(serverOrigin = origin) { Api(it, client) }
        ui.setContent { Peluang(model) }
        tap("Mulai")
        ui.onNodeWithText("Alamat server HTTPS").assertDoesNotExist()
        ui.onNodeWithText("Kata sandi").assertDoesNotExist()
        assertEquals(0, server.requestCount)
        tap("Panitia Acara")
        awaitText("Halo, Panitia Acara")
        ui.onNodeWithText("Buat permintaan").assertExists()
        ui.onNodeWithText("Profil dan slot").assertDoesNotExist()
        ui.onNodeWithText("Akun").assertDoesNotExist()
        assertEquals("/api/v1/ready", server.takeRequest().path)
        val request = server.takeRequest()
        assertEquals("/api/v1/auth/guest", request.path)
        assertEquals("POST", request.method)
        assertEquals(origin, request.getHeader("Origin"))
        assertEquals("""{"username":"panitia"}""", request.body.readUtf8())
        assertEquals("peluang_session=demo.test", server.takeRequest().getHeader("Cookie"))
        awaitText("Laporan pemenuhan")
        assertEquals("/api/v1/overview", server.takeRequest().path)
        ui.onNodeWithText("Keluar").performClick()
        awaitText("Mulai")
        assertFalse(model.isDemo)
        assertEquals("/api/v1/auth/logout", server.takeRequest().path)

        val supplier = """{"username":"dapur_jaya","is_admin":false}"""
        server.enqueue(MockResponse().setBody("""{"ready":true}"""))
        server.enqueue(MockResponse().addHeader("Set-Cookie", "peluang_session=demo.next; Secure; HttpOnly; Path=/").setBody(supplier))
        server.enqueue(MockResponse().setBody(supplier))
        overview()
        tap("Mulai")
        tap("Dapur Jaya")
        awaitText("Halo, Dapur Jaya")
        awaitText("Profil dan slot")
        ui.onNodeWithText("Buat permintaan").assertDoesNotExist()
        awaitText("Laporan pemenuhan")
        tap("Pemesan")
        awaitText("Buat permintaan")
        assertEquals(9, server.requestCount)
        server.enqueue(MockResponse().setBody("[]"))
        tap("Buat permintaan")
        awaitText("Nasi ayam")
        ui.waitUntil(15000) { server.requestCount == 10 && !model.busy }
        assertNull(server.takeRequest().getHeader("Cookie"))
        val next = server.takeRequest()
        assertNull(next.getHeader("Cookie"))
        assertEquals("""{"username":"dapur_jaya"}""", next.body.readUtf8())
        assertEquals("peluang_session=demo.next", server.takeRequest().getHeader("Cookie"))
    }

    @Test fun unavailableDemoDoesNotSwitchToPasswordLogin() {
        server.enqueue(MockResponse().setBody("""{"ready":true}"""))
        server.enqueue(MockResponse().setResponseCode(404))
        val model = AppModel(serverOrigin = origin) { Api(it, client) }
        ui.setContent { Peluang(model) }
        tap("Mulai")
        tap("Dapur Melati")
        awaitText("Mode demo tidak aktif di server ini.")
        ui.onNodeWithText("Kata sandi").assertDoesNotExist()
        tap("Saya sudah punya akun")
        ui.onNodeWithText("Kata sandi").assertExists()
        assertEquals(2, server.requestCount)
        assertFalse(model.isDemo)
    }

    @Test fun loginNavigateAndExpireSession() {
        server.enqueue(MockResponse().setBody("""{"ready":true}"""))
        server.enqueue(MockResponse().addHeader("Set-Cookie", "peluang_session=demo; Secure; HttpOnly; Path=/").setBody("""{"username":"buyer","is_admin":false}"""))
        server.enqueue(MockResponse().setBody("""{"username":"buyer","is_admin":false}"""))
        overview()
        server.enqueue(MockResponse().setResponseCode(401))
        val model = AppModel(serverOrigin = "") { Api(it, client) }
        ui.setContent { Peluang(model) }
        tap("Saya sudah punya akun")
        ui.onNodeWithText("Masuk").assertIsNotEnabled()
        ui.onNodeWithText("Alamat server HTTPS").performTextInput(origin)
        ui.onNodeWithText("Nama pengguna").performTextInput("buyer")
        ui.onNodeWithText("Kata sandi").performTextInput("example")
        ui.onNodeWithText("Masuk").performScrollTo().performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Kebutuhan").fetchSemanticsNodes().isNotEmpty() }
        awaitText("Laporan pemenuhan")
        ui.onNodeWithText("Kebutuhan").performScrollTo().performClick()
        awaitText("Mulai")
        ui.onNodeWithText("Sesi berakhir. Masuk kembali.").assertExists()
        ui.onNodeWithText("Kebutuhan").assertDoesNotExist()
    }
}
