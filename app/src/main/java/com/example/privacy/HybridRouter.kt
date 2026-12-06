package com.example.privacy

import android.net.Uri
import android.webkit.WebResourceResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.util.concurrent.TimeUnit

sealed class ServerCheckResult {
    data class Success(val statusCode: Int, val latencyMs: Long) : ServerCheckResult()
    data class Failure(val message: String) : ServerCheckResult()
}

class HybridRouter {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun testCustomServerConnection(
        baseUrl: String,
        headerName: String,
        headerValue: String
    ): ServerCheckResult = withContext(Dispatchers.IO) {
        val trimmed = baseUrl.trim()
        if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) {
            return@withContext ServerCheckResult.Failure("Server URL must start with https:// or http://")
        }
        val probeUrl = if (trimmed.contains("{url}")) {
            trimmed.replace("{url}", Uri.encode("https://example.com"))
        } else {
            trimmed
        }

        val start = System.currentTimeMillis()
        runCatching {
            val reqBuilder = Request.Builder()
                .url(probeUrl)
                .head()
                .header("DNT", "1")
                .header("Sec-GPC", "1")
            if (headerName.isNotBlank() && headerValue.isNotBlank()) {
                reqBuilder.header(headerName.trim(), headerValue.trim())
            }
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val elapsed = System.currentTimeMillis() - start
                if (resp.code == 405) {
                    // Server doesn't support HEAD; retry lightweight GET
                    val getReq = reqBuilder.get().build()
                    client.newCall(getReq).execute().use { getResp ->
                        ServerCheckResult.Success(getResp.code, System.currentTimeMillis() - start)
                    }
                } else {
                    ServerCheckResult.Success(resp.code, elapsed)
                }
            }
        }.getOrElse { err ->
            ServerCheckResult.Failure(err.localizedMessage ?: "Connection failed")
        }
    }

    fun fetchViaCustomServer(
        targetUrl: String,
        requestHeaders: Map<String, String>,
        serverBaseUrl: String,
        headerName: String,
        headerValue: String,
        isMainFrame: Boolean
    ): WebResourceResponse? {
        val base = serverBaseUrl.trim()
        if (base.isEmpty() || (!base.startsWith("https://") && !base.startsWith("http://"))) {
            return if (isMainFrame) {
                buildErrorHtmlResponse(
                    title = "Custom Server Not Configured",
                    detail = "Custom Server mode is active, but no valid private server URL is set. Open Privacy & Routing Settings to configure your server URL or switch back to On-Device Shield."
                )
            } else {
                emptyBlockedResponse()
            }
        }

        val encodedTarget = Uri.encode(targetUrl)
        val endpointUrl = when {
            base.contains("{url}") -> base.replace("{url}", encodedTarget)
            base.contains("?") -> "$base&url=$encodedTarget"
            else -> "$base?url=$encodedTarget"
        }

        return runCatching {
            val builder = Request.Builder()
                .url(endpointUrl)
                .get()
                .header("DNT", "1")
                .header("Sec-GPC", "1")

            requestHeaders["Accept"]?.let { builder.header("Accept", it) }
            if (headerName.isNotBlank() && headerValue.isNotBlank()) {
                builder.header(headerName.trim(), headerValue.trim())
            }

            val response = client.newCall(builder.build()).execute()
            val bodyBytes = response.body?.bytes() ?: ByteArray(0)
            val contentType = response.header("Content-Type") ?: "text/html; charset=utf-8"
            val mimeType = contentType.substringBefore(";").trim().ifEmpty { "text/html" }
            val encoding = contentType.substringAfter("charset=", "utf-8")
                .substringBefore(";")
                .trim()
                .ifEmpty { "utf-8" }

            val safeHeaders = mutableMapOf<String, String>()
            response.header("Cache-Control")?.let { safeHeaders["Cache-Control"] = it }

            val statusCode = if (response.code in 200..599) response.code else 200
            val reason = response.message.ifBlank { "OK" }
            response.close()

            WebResourceResponse(
                mimeType,
                encoding,
                statusCode,
                reason,
                safeHeaders,
                ByteArrayInputStream(bodyBytes)
            )
        }.getOrElse { err ->
            if (isMainFrame) {
                buildErrorHtmlResponse(
                    title = "Private Server Unreachable",
                    detail = "Bastion refused to fall back to direct third-party routing. Could not reach your configured server ($base): ${err.localizedMessage ?: "Network error"}"
                )
            } else {
                emptyBlockedResponse()
            }
        }
    }

    companion object {
        fun emptyBlockedResponse(): WebResourceResponse = WebResourceResponse(
            "text/plain",
            "utf-8",
            204,
            "Blocked by Bastion",
            emptyMap(),
            ByteArrayInputStream(ByteArray(0))
        )

        private fun buildErrorHtmlResponse(title: String, detail: String): WebResourceResponse {
            val safeTitle = title.replace("<", "&lt;").replace(">", "&gt;")
            val safeDetail = detail.replace("<", "&lt;").replace(">", "&gt;")
            val html = """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <style>
                    body { background:#0B0E14; color:#F0F4F8; font-family:sans-serif; padding:32px 24px; margin:0; }
                    .card { background:#131822; border:1px solid #2D384D; border-radius:16px; padding:24px; max-width:520px; margin:40px auto; }
                    .badge { display:inline-block; background:#4A1219; color:#FF4D5A; font-size:12px; font-weight:600; padding:4px 10px; border-radius:999px; margin-bottom:14px; }
                    h1 { font-size:20px; margin:0 0 10px 0; }
                    p { color:#94A3B8; font-size:14px; line-height:1.55; margin:0; }
                  </style>
                </head>
                <body>
                  <div class="card">
                    <span class="badge">ZERO-FALLBACK PRIVACY LOCK</span>
                    <h1>$safeTitle</h1>
                    <p>$safeDetail</p>
                  </div>
                </body>
                </html>
            """.trimIndent()
            return WebResourceResponse(
                "text/html",
                "utf-8",
                502,
                "Bad Gateway",
                emptyMap(),
                ByteArrayInputStream(html.toByteArray(Charsets.UTF_8))
            )
        }
    }
}
