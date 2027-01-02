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
import java.net.URLDecoder
import java.net.URLEncoder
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

                        // Single base folder holding the whole site (the site
                        // generator puts everything under the car's name).
                        val baseFolder = detectBaseFolder(zip)
                        val key = OfflineStore.keyFor(decodedPath)
                        val prefix = "https://offline.lemon.app/$key/"
                        val encodedBase = URLEncoder.encode(baseFolder, "UTF-8")
                        val startUrl = "$prefix$encodedBase/"

                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView,
                                request: WebResourceRequest,
                            ): WebResourceResponse? {
                                val url = request.url.toString()
                                if (!url.startsWith(prefix)) return null // not ours: let it fail (offline)
                                val rel = URLDecoder.decode(url.removePrefix(prefix), "UTF-8")
                                    .trimStart('/')
                                val entryName = when {
                                    rel.isEmpty() || rel.endsWith("/") -> {
                                        val dir = if (baseFolder.isEmpty()) rel else "$baseFolder/$rel"
                                        dir + "index.html"
                                    }
                                    baseFolder.isEmpty() -> rel
                                    else -> "$baseFolder/$rel"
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

                        android.util.Log.d("LemonUI", "OfflineManual load url=$startUrl base=$baseFolder")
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
 * The bundle zip contains exactly one top-level folder (the car's name);
 * everything the site links to lives under it. Returns "" for unexpected
 * layouts (entries at the zip root), in which case entry names are used
 * as-is.
 */
private fun detectBaseFolder(zip: ZipFile): String {
    val entries = zip.entries()
    var base: String? = null
    while (entries.hasMoreElements()) {
        val name = entries.nextElement().name
        val top = name.substringBefore('/')
        if (base == null) base = top
        else if (top != base) return ""
    }
    return base ?: ""
}

private fun notFound(url: String): WebResourceResponse = WebResourceResponse(
    "text/html",
    "UTF-8",
    ByteArrayInputStream("<html><body><p>404 — $url</p></body></html>".toByteArray()),
)