package io.github.jyunlion.healthhub.garmin

import io.github.jyunlion.healthhub.remote.HttpAnswer
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlConnectionGarminHttpTest {
    private fun exchange(response: String, call: suspend (GarminHttp) -> HttpAnswer): Pair<List<String>, HttpAnswer> {
        val request = mutableListOf<String>()
        var answer: HttpAnswer? = null
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            val worker = thread {
                server.accept().use { socket ->
                    val reader = socket.getInputStream().bufferedReader()
                    request += generateSequence(reader::readLine).takeWhile(String::isNotEmpty)
                    socket.getOutputStream().write(response.toByteArray())
                }
            }
            runTest { answer = call(UrlConnectionGarminHttp("http://127.0.0.1:${server.localPort}")) }
            worker.join()
        }
        return request to checkNotNull(answer)
    }

    @Test
    fun `posts without a body and returns the text`() {
        val (request, answer) = exchange("HTTP/1.1 200 OK\r\nContent-Length: 5\r\n\r\na.b.c") {
            it.send("POST", "/token", "ApiKey k")
        }
        assertEquals("POST /token HTTP/1.1", request.first())
        assertTrue("Authorization: ApiKey k" in request)
        assertTrue("Accept: */*" in request)
        assertTrue("Content-Length: 0" in request)
        assertEquals(HttpAnswer(200, "a.b.c"), answer)
    }

    @Test
    fun `returns error statuses instead of throwing`() {
        val (request, answer) = exchange(
            "HTTP/1.1 401 Unauthorized\r\nWWW-Authenticate: Bearer\r\nContent-Length: 0\r\n\r\n",
        ) { it.send("GET", "/data?x=1", "Bearer t") }
        assertEquals("GET /data?x=1 HTTP/1.1", request.first())
        assertTrue("Accept: application/json" in request)
        assertEquals(HttpAnswer(401, ""), answer)
    }
}
