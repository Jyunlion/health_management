package io.github.jyunlion.healthhub.garmin

import io.github.jyunlion.healthhub.remote.HttpAnswer
import io.github.jyunlion.healthhub.remote.httpCall
import java.io.IOException

fun interface GarminHttp {
    @Throws(IOException::class)
    suspend fun send(method: String, path: String, authorization: String): HttpAnswer
}

class UrlConnectionGarminHttp(
    private val baseUrl: String = "https://personal.connectapi.garmin.com",
) : GarminHttp {
    override suspend fun send(method: String, path: String, authorization: String): HttpAnswer = httpCall(
        url = baseUrl + path,
        method = method,
        headers = mapOf(
            "Authorization" to authorization,
            "Accept" to if (method == "GET") "application/json" else "*/*",
        ),
        body = if (method == "POST") ByteArray(0) else null,
    )
}
