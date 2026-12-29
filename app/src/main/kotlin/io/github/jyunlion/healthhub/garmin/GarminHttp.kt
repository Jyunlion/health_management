package io.github.jyunlion.healthhub.garmin

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class HttpAnswer(val status: Int, val body: String)

fun interface GarminHttp {
    @Throws(IOException::class)
    suspend fun send(method: String, path: String, authorization: String): HttpAnswer
}

class UrlConnectionGarminHttp(
    private val baseUrl: String = "https://personal.connectapi.garmin.com",
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : GarminHttp {
    override suspend fun send(method: String, path: String, authorization: String): HttpAnswer =
        withContext(dispatcher) {
            val connection = URL(baseUrl + path).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = method
                connection.connectTimeout = TIMEOUT_MILLIS
                connection.readTimeout = TIMEOUT_MILLIS
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Authorization", authorization)
                connection.setRequestProperty("Accept", if (method == "GET") "application/json" else "*/*")
                if (method == "POST") {
                    connection.doOutput = true
                    connection.outputStream.close()
                }
                val status = connection.responseCode
                val stream = if (status < HttpURLConnection.HTTP_BAD_REQUEST) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }
                HttpAnswer(status, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
            } finally {
                connection.disconnect()
            }
        }

    private companion object {
        const val TIMEOUT_MILLIS = 30_000
    }
}
