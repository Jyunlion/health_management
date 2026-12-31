package io.github.jyunlion.healthhub.remote

import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpTest {
    @Test
    fun `cancelling closes a connection that is still waiting for its answer`() {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            val received = CountDownLatch(1)
            val closed = CountDownLatch(1)
            thread {
                server.accept().use { socket ->
                    val reader = socket.getInputStream().bufferedReader()
                    while (reader.readLine().isNotEmpty()) continue
                    received.countDown()
                    if (reader.read() == -1) closed.countDown()
                }
            }
            var failure: Throwable? = null
            runBlocking(Dispatchers.Default) {
                val call = launch {
                    try {
                        httpCall("http://127.0.0.1:${server.localPort}", "GET", emptyMap(), readTimeoutMillis = 60_000)
                    } catch (thrown: Exception) {
                        failure = thrown
                        throw thrown
                    }
                }
                assertTrue(received.await(5, TimeUnit.SECONDS))
                withTimeout(5_000) { call.cancelAndJoin() }
            }
            assertTrue(closed.await(5, TimeUnit.SECONDS))
            assertTrue(failure is CancellationException)
        }
    }
}
