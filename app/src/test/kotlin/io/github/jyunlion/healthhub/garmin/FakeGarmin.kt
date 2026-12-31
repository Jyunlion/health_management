package io.github.jyunlion.healthhub.garmin

import io.github.jyunlion.healthhub.remote.ApiKeyStore
import io.github.jyunlion.healthhub.remote.HttpAnswer

class FakeGarmin : GarminHttp {
    val requests = mutableListOf<String>()
    val answers = mutableMapOf<String, (String) -> HttpAnswer>()
    var validToken = "a.b.1"
    var keyAccepted = true

    override suspend fun send(method: String, path: String, authorization: String): HttpAnswer {
        requests += "$method $path"
        if (method == "POST") {
            return if (keyAccepted && authorization == "ApiKey good") HttpAnswer(200, validToken) else HttpAnswer(401, "")
        }
        if (authorization != "Bearer $validToken") return HttpAnswer(401, "")
        return answers.entries.firstOrNull { it.key in path }?.value?.invoke(path) ?: HttpAnswer(200, "")
    }
}

class FakeApiKeyStore(var stored: String? = null, private val writable: Boolean = true) : ApiKeyStore {
    var readable = true

    override suspend fun read(): String? = stored?.takeIf { readable }

    override suspend fun isStored(): Boolean = stored != null

    override suspend fun write(apiKey: String): Boolean {
        if (writable) stored = apiKey
        return writable
    }

    override suspend fun clear() {
        stored = null
    }
}
