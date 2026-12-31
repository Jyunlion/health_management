package io.github.jyunlion.healthhub.remote

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HttpAnswer(val status: Int, val body: String)

private const val CONNECT_TIMEOUT_MILLIS = 30_000

@Throws(IOException::class)
suspend fun httpCall(
    url: String,
    method: String,
    headers: Map<String, String>,
    body: ByteArray? = null,
    readTimeoutMillis: Int = CONNECT_TIMEOUT_MILLIS,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
): HttpAnswer = withContext(dispatcher) {
    val connection = URL(url).openConnection() as HttpURLConnection
    val closing = launch(start = CoroutineStart.UNDISPATCHED) {
        try {
            awaitCancellation()
        } finally {
            connection.disconnect()
        }
    }
    try {
        connection.requestMethod = method
        connection.connectTimeout = CONNECT_TIMEOUT_MILLIS
        connection.readTimeout = readTimeoutMillis
        connection.instanceFollowRedirects = false
        headers.forEach(connection::setRequestProperty)
        if (body != null) {
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }
        }
        val status = connection.responseCode
        val stream = if (status < HttpURLConnection.HTTP_BAD_REQUEST) connection.inputStream else connection.errorStream
        HttpAnswer(status, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
    } catch (failure: IOException) {
        ensureActive()
        throw failure
    } finally {
        closing.cancel()
    }
}
