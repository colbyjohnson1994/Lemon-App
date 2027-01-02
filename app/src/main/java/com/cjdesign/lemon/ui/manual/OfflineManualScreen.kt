package com.cjdesign.lemon.ui.manual

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavHostController
import com.cjdesign.lemon.App
import com.cjdesign.lemon.net.OfflineStore
import com.cjdesign.lemon.net.ResourceMime
import com.cjdesign.lemon.util.PathUtils
import java.io.ByteArrayInputStream
import java.net.URI
import java.net.URLDecoder
import java.util.zip.ZipFile

/**
 * Fully offline manual viewer: serves the downloaded .zip bundle straight
 * from disk inside a WebView.
 *
 * The bundle is a self-contained site (rewritten relative links, images,
 * styles) under one base folder, so we fabricate a URL space
 * `https://offline.lemon.app/<key>/<BaseFolder>/` and answer every request
 * from the zip in [android.webkit.WebViewClient.shouldInterceptRequest].
 * Nothing touches the network — no server lag, works in airplane mode.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun OfflineManualRoute(
    navController: NavHostController,
    decodedPath: String,
) {
    val zipFile = remember(decodedPath) { OfflineStore.zipFile(App.instance, decodedPath) }
    val title = PathUtils.segmentLabel(decodedPath.substringAfterLast('/')).ifBlank { "Offline manual" }

    if (!zipFile.exists()) {
        // Bundle vanished (cache cleared) — explain instead of showing a blank page.
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(onClick = { navController.navigateUp() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                )
            },
        ) { inner ->
            Column(modifier = Modifier.fillMaxSize().padding(inner).padding(24.dp)) {
                Text("This manual's offline copy is gone.", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    "The device cache was cleared. Go back to the Garage and download it again.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        return
    }

    val loadProgress = remember { mutableFloatStateOf(0f) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val zipHolder = remember { mutableStateOf<ZipFile?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
            runCatching { zipHolder.value?.close() }
        }
    }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("$title (offline)") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { inner ->
        Box(modifier = Modifier.fillMaxSize().padding(inner)) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        webViewRef = this
                        settings.javaScriptEnabled = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false

                        val zip = ZipFile(zipFile)
                        zipHolder.value = zip

                        // The site generator nests the whole site under one
                        // folder ("Year Make Model"); its root page is that
                        // folder's index.html. Find that folder so the
                        // fabricated URL space maps 1:1 onto zip entries.
                        val rootFolder = detectSiteRoot(zip)
                        val key = OfflineStore.keyFor(decodedPath)
                        // Encoded prefix for loadUrl (spaces -> %20 etc.).
                        val prefix = URI("https", "offline.lemon.app", "/$key/$rootFolder", null).toString()
                        // Raw prefix for matching decoded request URLs.
                        val prefixRaw = "https://offline.lemon.app/$key/$rootFolder"
                        val startUrl = prefix

                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView,
                                request: WebResourceRequest,
                            ): WebResourceResponse? {
                                val url = request.url.toString()
                                val decodedUrl = runCatching { URLDecoder.decode(url, "UTF-8") }
                                    .getOrDefault(url)
                                if (!decodedUrl.startsWith(prefixRaw)) return null // not ours: let it fail (offline)
                                // Path inside the site (the base folder is NOT
                                // re-added: it is already part of prefixRaw).
                                val rel = decodedUrl.removePrefix(prefixRaw).trimStart('/')
                                val entryName = when {
                                    rel.isEmpty() || rel.endsWith("/") -> "$rootFolder${rel}index.html"
                                    else -> "$rootFolder$rel"
                                }
                                val entry = zip.getEntry(entryName)
                                    ?: return notFound(url)
                                val bytes = runCatching {
                                    zip.getInputStream(entry).use { it.readBytes() }
                                }.getOrNull() ?: return notFound(url)
                                return WebResourceResponse(
                                    ResourceMime.sniff(bytes, entryName),
                                    null,
                                    ByteArrayInputStream(bytes),
                                )
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress.value = newProgress.toFloat()
                            }
                        }

                        android.util.Log.d("LemonUI", "OfflineManual load url=$startUrl root=$rootFolder")
                        loadUrl(startUrl)
                    }
                },
            )
            if (loadProgress.value in 1f..99f) {
                LinearProgressIndicator(
                    progress = { loadProgress.value / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * The site root folder inside the bundle zip, with a trailing "/" ("" when
 * entries sit at the zip root). The generator nests everything under one
 * folder ("Year Make Model") whose root page is index.html, so we locate the
 * shallowest index.html entry and use its parent directory. Falls back to the
 * single top-level folder when no index.html exists.
 */
private fun detectSiteRoot(zip: ZipFile): String {
    val entries = zip.entries()
    var root: String? = null
    var rootDepth = Int.MAX_VALUE
    while (entries.hasMoreElements()) {
        val name = entries.nextElement().name
        if (!name.endsWith("index.html")) continue
        val parent = name.removeSuffix("index.html") // keeps the trailing '/'
        val depth = parent.count { it == '/' }
        if (depth < rootDepth) {
            rootDepth = depth
            root = parent
        }
    }
    if (root != null) return root
    // Fallback: everything under one top-level folder.
    val entries2 = zip.entries()
    var top: String? = null
    while (entries2.hasMoreElements()) {
        val t = entries2.nextElement().name.substringBefore('/')
        if (top == null) top = t else if (t != top) return ""
    }
    return if (top != null && zip.getEntry("$top/index.html") != null) "$top/" else ""
}

private fun notFound(url: String): WebResourceResponse = WebResourceResponse(
    "text/html",
    "UTF-8",
    ByteArrayInputStream("<html><body><p>404 — $url</p></body></html>".toByteArray()),
)