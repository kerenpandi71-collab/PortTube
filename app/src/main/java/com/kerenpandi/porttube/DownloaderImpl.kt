package com.kerenpandi.porttube

import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import java.util.concurrent.TimeUnit

class DownloaderImpl : Downloader() {

    private val client = okhttp3.OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    override fun execute(request: Request): Response {
        val builder = okhttp3.Request.Builder().url(request.url())

        val headers = request.headers()
        for ((name, values) in headers) {
            if (values.isNullOrEmpty()) continue
            builder.removeHeader(name)
            for (value in values) builder.addHeader(name, value)
        }

        when (request.httpMethod()) {
            "POST" -> {
                val body = okhttp3.RequestBody.create(null, request.dataToSend() ?: ByteArray(0))
                builder.post(body)
            }
            "HEAD" -> builder.head()
            else -> builder.get()
        }

        client.newCall(builder.build()).execute().use { resp ->
            val bodyText = resp.body?.string() ?: ""
            return Response(
                resp.code,
                resp.message,
                resp.headers.toMultimap(),
                bodyText,
                resp.request.url.toString()
            )
        }
    }
}
