package app.moviebox.ext

import app.moviebox.api.ProviderHost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Headers.Companion.toHeaders
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

class HttpHost(private val client: OkHttpClient) : ProviderHost {
    override val userAgent: String =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    override suspend fun get(url: String, headers: Map<String, String>): String =
        execute(Request.Builder().url(url).headers(withUa(headers).toHeaders()).build())

    override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>): String =
        execute(
            Request.Builder().url(url).headers(withUa(headers).toHeaders())
                .post(body.toRequestBody(contentType.toMediaTypeOrNull())).build()
        )

    private fun withUa(h: Map<String, String>) =
        if (h.keys.any { it.equals("User-Agent", true) }) h else h + ("User-Agent" to userAgent)

    private suspend fun execute(request: Request): String = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code} for ${request.url}")
            r.body?.string().orEmpty()
        }
    }
}
