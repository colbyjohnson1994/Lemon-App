package com.cjdesign.lemon.ui.manual

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.cjdesign.lemon.App
import com.cjdesign.lemon.ui.Routes
import com.cjdesign.lemon.ui.common.BookmarkDialog
import com.cjdesign.lemon.ui.common.saveBookmark
import com.cjdesign.lemon.ui.goBrowseHome
import com.cjdesign.lemon.ui.theme.ThemePickerDialog
import com.cjdesign.lemon.util.PathUtils
import com.cjdesign.lemon.vm.SessionViewModel
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * WebView viewer for manual content pages (procedures, diagrams, tables).
 *
 * - Serves every subresource from the on-disk cache when available, so
 *   previously visited pages keep working offline (css, icons, text).
 * - Shows a progress bar while the page loads.
 * - Toolbar: back (always returns to the folder the user came from —
 *   walking the WebView's history instead trapped users in the site's
 *   link tree), home (manual index), theme switching, bookmarking.
 */
@Composable
fun ManualRoute(
    navController: NavHostController,
    decodedPath: String,
) {
    val selectedPath by App.vehicleSelection.selectedPath.collectAsState()
    val url = PathUtils.toUrl(App.settings.baseUrl.value, decodedPath)
    val activityOwner = androidx.activity.compose.LocalActivity.current as androidx.activity.ComponentActivity
    val sessionVm: SessionViewModel = viewModel(activityOwner, "session") { SessionViewModel() }
    val scope = rememberCoroutineScope()

    // Mutable state object (not a delegated local) so the WebView client
    // closures can update it from non-Compose threads.
    val loadProgress = remember { mutableFloatStateOf(0f) }
    var showBookmarkDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    // Remember which manual this page belongs to (for bookmark association
    // and in-manual search), unless the session already knows.
    LaunchedEffect(decodedPath) {
        val root = decodedPath.split('/').take(3).joinToString("/")
        if (sessionVm.manualPath.value == null) {
            sessionVm.setManualContext(root, sessionVm.vehicleId.value)
        }
    }

    // Make sure the page itself is cached for offline use.
    LaunchedEffect(url) {
        runCatching { App.client.fetchPageHtml(decodedPath) }
    }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text(PathUtils.segmentLabel(decodedPath.substringAfterLast('/')).ifBlank { "Manual" }) },
                navigationIcon = {
                    // Back always returns to the folder the user came from.
                    // (The old in-page WebView history walk trapped users:
                    // every link followed inside the page added a history
                    // entry, so "back" could take many presses and never
                    // landed on the subdirectory they started from.)
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to the folder you came from")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        val sel = selectedPath
                        if (sel != null) {
                            navController.navigate(Routes.browsePath(PathUtils.encodeForNav(sel)))
                        } else {
                            goBrowseHome(navController)
                        }
                    }) {
                        Icon(Icons.Filled.Home, contentDescription = "Home of selected vehicle")
                    }
                    IconButton(onClick = { showThemeDialog = true }) {
                        Icon(Icons.Filled.Palette, contentDescription = "Theme")
                    }
                    IconButton(onClick = { showBookmarkDialog = true }) {
                        Icon(Icons.Filled.BookmarkAdd, contentDescription = "Bookmark this page")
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
                        settings.javaScriptEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false

                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView,
                                request: WebResourceRequest,
                            ): WebResourceResponse? {
                                val resourceUrl = request.url.toString()
                                // 1) Cache hit -> serve locally (works offline).
                                val cachedHtml = App.pageCache.getHtmlSync(resourceUrl)
                                if (cachedHtml != null) {
                                    return WebResourceResponse(
                                        "text/html", "UTF-8",
                                        ByteArrayInputStream(cachedHtml.toByteArray()),
                                    )
                                }
                                val cachedBin = App.pageCache.getResourceSync(resourceUrl)
                                if (cachedBin != null) {
                                    // Cached bytes have no recorded MIME; sniff it.
                                    val mime = com.cjdesign.lemon.net.ResourceMime.sniff(cachedBin, resourceUrl)
                                    android.util.Log.d("LemonUI", "WebView serve cached $resourceUrl as $mime")
                                    return WebResourceResponse(
                                        mime, null,
                                        ByteArrayInputStream(cachedBin),
                                    )
                                }
                                // 2) Miss -> fetch once, cache it, and serve.
                                val fetched = runCatching { fetchSync(resourceUrl) }.getOrNull() ?: return null
                                App.pageCache.putResourceSync(resourceUrl, fetched.first)
                                // Prefer the server's Content-Type; sniff as fallback.
                                val mime = fetched.second ?: com.cjdesign.lemon.net.ResourceMime.sniff(fetched.first, resourceUrl)
                                android.util.Log.d("LemonUI", "WebView serve fetched $resourceUrl as $mime")
                                return WebResourceResponse(
                                    mime, null,
                                    ByteArrayInputStream(fetched.first),
                                )
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress.value = newProgress.toFloat()
                            }
                        }

                        // Prefer the cached copy so the page opens instantly and
                        // works offline; fall back to a normal network load.
                        val cached = App.pageCache.getHtmlSync(url)
                        android.util.Log.d("LemonUI", "ManualRoute load url=$url cached=${cached != null}")
                        if (cached != null) {
                            loadDataWithBaseURL(url, cached, "text/html", "UTF-8", null)
                        } else {
                            loadUrl(url)
                        }
                    }
                },
            )
            // Progress indicator overlay while loading.
            if (loadProgress.value in 1f..99f) {
                LinearProgressIndicator(
                    progress = { loadProgress.value / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showBookmarkDialog) {
        BookmarkDialog(
            path = decodedPath,
            defaultTitle = PathUtils.segmentLabel(decodedPath.substringAfterLast('/')).ifBlank { "Manual page" },
            vehicleId = sessionVm.vehicleId.value,
            onDismiss = { showBookmarkDialog = false },
            onSave = { title, note ->
                scope.launch { saveBookmark(decodedPath, title, sessionVm.vehicleId.value, note) }
                showBookmarkDialog = false
            },
        )
    }

    if (showThemeDialog) {
        ThemePickerDialog(onDismiss = { showThemeDialog = false })
    }
}

private fun fetchSync(url: String): Pair<ByteArray, String?> {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 8_000
    connection.readTimeout = 15_000
    connection.setRequestProperty("User-Agent", "LemonManualsApp/1.0 (Android)")
    try {
        connection.connect()
        if (connection.responseCode in 200..299) {
            val contentType = connection.contentType
            val bytes = connection.inputStream.use { it.readBytes() }
            return bytes to contentType
        }
        error("HTTP ${connection.responseCode}")
    } finally {
        connection.disconnect()
    }
}