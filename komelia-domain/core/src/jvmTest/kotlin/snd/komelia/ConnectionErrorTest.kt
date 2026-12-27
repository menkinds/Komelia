package snd.komelia

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import java.net.ConnectException
import java.net.UnknownHostException
import java.nio.channels.UnresolvedAddressException
import java.security.cert.CertPathValidatorException
import javax.net.ssl.SSLHandshakeException
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConnectionErrorTest {
    // what Android reports in airplane mode, directly or wrapped by the http client
    private val airplaneMode = UnknownHostException(
        "Unable to resolve host \"k.example.com\": No address associated with hostname"
    )

    @Test
    fun airplaneModeIsAConnectionErrorAlsoWhenWrapped() {
        assertTrue(airplaneMode.isConnectionError())
        assertTrue(airplaneMode.isUnresolvedHostError())
        assertTrue(RuntimeException(airplaneMode).isConnectionError())
        assertTrue(IllegalStateException("request failed", RuntimeException(airplaneMode)).isUnresolvedHostError())
    }

    @Test
    fun unresolvedAddressIsAConnectionErrorThoughNotAnIOException() {
        // java.nio (ktor CIO engine) reports a missing DNS answer as an IllegalArgumentException
        assertTrue(UnresolvedAddressException().isConnectionError())
        assertTrue(UnresolvedAddressException().isUnresolvedHostError())
        assertTrue(IllegalStateException(UnresolvedAddressException()).isConnectionError())
    }

    @Test
    fun otherNetworkFailuresAreNotHostErrors() {
        assertTrue(ConnectException().isConnectionError())
        assertFalse(ConnectException().isUnresolvedHostError())
    }

    @Test
    fun certificateErrorsStayVisibleAlsoWhenWrapped() {
        assertFalse(SSLHandshakeException("bad certificate").isConnectionError())
        assertFalse(SSLHandshakeException("chain").apply { initCause(CertPathValidatorException()) }.isConnectionError())
        assertFalse(RuntimeException(SSLHandshakeException("bad certificate")).isConnectionError())
    }

    @Test
    fun errorResponsesAreNotConnectionErrors() = runTest {
        for (status in listOf(HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden, HttpStatusCode.BadGateway)) {
            val client = HttpClient(MockEngine { respond("", status) }) { expectSuccess = true }
            val error = runCatching { client.get("https://k.example.com") }.exceptionOrNull()!!
            assertFalse(error.isConnectionError(), "$status")
        }
    }
}
