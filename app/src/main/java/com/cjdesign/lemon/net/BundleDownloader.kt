package com.cjdesign.lemon.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads one vehicle manual as the site's self-contained .zip bundle —
 * the same "Download .zip for offline use" the website offers — instead of
 * crawling hundreds of pages one by one.
 *
 * The bundle endpoint is a POST with a trivial "captcha=human" form body
 * (the site uses it to keep crawlers out); the server then streams a zip
 * whose links are rewritten into a single offline site (index.html,
 * pages/N.html, images/...). One request, one connection: canceling the
 * download disconnects the socket, and the server stops generating the zip
 * as soon as its write fails — no lingering load.
 *
 * The zip is generated on the fly, so there is no Content-Length; progress
 * reports bytes received so far. Cancellation is honored between chunks:
 * the partial file is deleted and [CancellationException] is rethrown
 * (never swallowed — that is what kept the old crawler hammering the
 * server after "Cancel").
 */
object BundleDownloader {

    data class Result(val zipFile: File, val sizeBytes: Long)

    /** A bundle request the server refused; [httpCode] is its status. */
    class BundleException(val httpCode: Int, message: String) : Exception(message)

    suspend fun download(
        bundleUrl: String,
        targetZip: File,
        onProgress: (bytesDone: Long) -> Unit = {},
    ): Result = withContext(Dispatchers.IO) {
        val partial = File(targetZip.parentFile, targetZip.name + ".part")
        var connection: HttpURLConnection? = null
        try {
            connection = URL(bundleUrl).openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = 20_000
            // First bytes can take a while: the server builds the zip lazily.
            connection.readTimeout = 120_000
            connection.setRequestProperty("User-Agent", "LemonManualsApp/1.0 (Android)")
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            connection.outputStream.use { it.write("captcha=human".toByteArray()) }

            val code = connection.responseCode
            if (code !in 200..299) {
                throw BundleException(code, humanizeError(code, readBodySafe(connection)))
            }
            // The disabled-bundles response and error pages are plain text;
            // a real bundle always comes back as application/zip.
            val contentType = connection.contentType ?: ""
            if (!contentType.contains("zip", ignoreCase = true)) {
                val body = readBodySafe(connection)
                throw BundleException(
                    code,
                    body.ifBlank { "Server did not return a zip bundle (HTTP $code)." },
                )
            }

            targetZip.parentFile?.mkdirs()
            var total = 0L
            var lastReport = 0L
            partial.outputStream().buffered().use { out ->
                val input = connection.inputStream
                    ?: error("No response body for the bundle")
                val buf = ByteArray(16 * 1024)
                while (true) {
                    // Cooperative cancellation: throws when the download job
                    // was canceled, and the finally block below disconnects.
                    coroutineContext.ensureActive()
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    total += n
                    val now = System.currentTimeMillis()
                    if (now - lastReport >= 250) {
                        lastReport = now
                        onProgress(total)
                    }
                }
            }
            coroutineContext.ensureActive()
            onProgress(total)

            if (targetZip.exists()) targetZip.delete()
            if (!partial.renameTo(targetZip)) error("Could not save the downloaded bundle")
            Result(targetZip, targetZip.length())
        } catch (e: kotlinx.coroutines.CancellationException) {
            partial.delete()
            throw e
        } catch (e: Exception) {
            partial.delete()
            // A failure while the job is already cancelled (e.g. a read
            // timeout after disconnect) is still a cancellation, not an error.
            if (!coroutineContext.isActive) throw kotlinx.coroutines.CancellationException("download cancelled", e)
            throw e
        } finally {
            // Closing the socket is what actually releases the server: its
            // zip stream write fails and generation stops.
            connection?.disconnect()
        }
    }

    /** Reads an error response body (servers send human-readable reasons). */
    private fun readBodySafe(connection: HttpURLConnection): String = runCatching {
        val stream = connection.errorStream ?: connection.inputStream ?: return ""
        stream.use { it.readBytes().toString(Charsets.UTF_8) }.trim()
    }.getOrDefault("")

    private fun humanizeError(code: Int, body: String): String = when (code) {
        404 -> "This manual doesn't have a .zip bundle on the server."
        403 -> "The server rejected the download request."
        429 -> "Zip download rate limit reached on the server. " +
            (body.ifBlank { "Try again later." })
        503 -> "The server is busy generating other .zip downloads right now. " +
            (body.ifBlank { "Try again in a few minutes." })
        else -> "HTTP $code for the bundle download." +
            if (body.isNotBlank()) " ${body.take(300)}" else ""
    }
}