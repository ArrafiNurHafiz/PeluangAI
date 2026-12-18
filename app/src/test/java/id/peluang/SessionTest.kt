package id.peluang

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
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

    @Test fun loginNavigateAndExpireSession() {
        server.enqueue(MockResponse().setBody("""{"ready":true}"""))
        server.enqueue(MockResponse().addHeader("Set-Cookie", "peluang_session=demo; Secure; HttpOnly; Path=/").setBody("""{"username":"buyer","is_admin":false}"""))
        server.enqueue(MockResponse().setBody("""{"username":"buyer","is_admin":false}"""))
        server.enqueue(MockResponse().setResponseCode(401))
        val model = AppModel { Api(it, client) }
        ui.setContent { Peluang(model) }
        ui.onNodeWithText("Alamat server HTTPS").performTextInput(origin)
        ui.onNodeWithText("Nama pengguna").performTextInput("buyer")
        ui.onNodeWithText("Kata sandi").performTextInput("example")
        ui.onNodeWithText("Masuk").performScrollTo().performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Kebutuhan").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Kebutuhan").performScrollTo().performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Masuk").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Sesi berakhir. Masuk kembali.").assertExists()
        ui.onNodeWithText("Kebutuhan").assertDoesNotExist()
    }
}
