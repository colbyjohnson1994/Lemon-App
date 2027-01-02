package com.cjdesign.lemon.vm

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.cjdesign.lemon.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Checks the app's GitHub repository for newer releases and lets the user
 * download and install them. Android cannot silently install APKs, so the
 * flow downloads the release APK with progress and then hands it to the
 * system package installer (the user confirms the install).
 */
class UpdateManager(private val context: Context) {

    data class ReleaseInfo(
        val version: String,
        val tagName: String,
        val apkUrl: String,
        val htmlUrl: String,
        val notes: String,
    )

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data class UpToDate(val remoteVersion: String) : State
        data class Available(val info: ReleaseInfo) : State
        data class Failed(val message: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    /** 0f..1f while an update APK is downloading, null otherwise. */
    private val _downloadProgress = MutableStateFlow<Float?>(null)
    val downloadProgress: StateFlow<Float?> = _downloadProgress.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val checkedOnce = AtomicBoolean(false)

    companion object {
        /** The GitHub repository that publishes this app's releases. */
        const val REPO = "colbyjohnson1994/Lemon-App"
        private const val API_URL = "https://api.github.com/repos/$REPO/releases/latest"
    }

    /** Called once per app launch; skips duplicate checks in the same process. */
    fun checkOnLaunch() {
        if (checkedOnce.compareAndSet(false, true)) {
            checkNow()
        }
    }

    /**
     * Background check used by the periodic update worker: fetches the latest
     * release and posts the "update available" notification when one is
     * newer than the installed version. Never touches the UI [state], and
     * stays quiet when up to date or unreachable. Returns true when it
     * notified about an update.
     */
    suspend fun checkSilently(): Boolean {
        val info = runCatching { fetchLatest() }.getOrNull() ?: return false
        if (!isNewer(info.version, BuildConfig.VERSION_NAME)) return false
        android.util.Log.d("LemonUI", "Background update check: newer version ${info.version} available")
        com.cjdesign.lemon.util.Notifications.ensureChannels(context)
        com.cjdesign.lemon.util.Notifications.showUpdateAvailable(
            context, info.version, info.htmlUrl,
        )
        return true
    }

    /** Fetch the latest release and update [state]. */
    fun checkNow() {
        scope.launch {
            _state.value = State.Checking
            android.util.Log.d("LemonUI", "Update check started against ${API_URL}")
            val result = runCatching { fetchLatest() }
            result.fold(
                onSuccess = { info ->
                    if (info == null) {
                        // No releases published yet — nothing to show.
                        android.util.Log.d("LemonUI", "Update check: no releases found")
                        _state.value = State.Idle
                    } else if (isNewer(info.version, BuildConfig.VERSION_NAME)) {
                        android.util.Log.d("LemonUI", "Update check: newer version ${info.version} available")
                        _state.value = State.Available(info)
                        // Notify outside the app too, so the user learns about
                        // the update even when they never reopen LEMON. One
                        // notification per release per install.
                        com.cjdesign.lemon.util.Notifications.ensureChannels(context)
                        com.cjdesign.lemon.util.Notifications.showUpdateAvailable(
                            context, info.version, info.htmlUrl,
                        )
                    } else {
                        android.util.Log.d("LemonUI", "Update check: up to date (latest ${info.version})")
                        _state.value = State.UpToDate(info.version)
                    }
                },
                onFailure = { e ->
                    android.util.Log.w("LemonUI", "Update check failed", e)
                    _state.value = State.Failed(e.message ?: "Could not check for updates")
                },
            )
        }
    }

    private fun fetchLatest(): ReleaseInfo? {
        val connection = URL(API_URL).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", "LemonManualsApp/${BuildConfig.VERSION_NAME} (Android)")
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.connect()
            return when (connection.responseCode) {
                404 -> null // repository has no releases yet
                in 200..299 -> {
                    val text = connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
                    val obj = JSONObject(text)
                    val tag = obj.optString("tag_name", "")
                    val notes = obj.optString("body", "")
                    var apkUrl: String? = null
                    val assets = obj.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.optJSONObject(i) ?: continue
                            val name = asset.optString("name", "")
                            if (name.endsWith(".apk")) {
                                apkUrl = asset.optString("browser_download_url", "")
                                break
                            }
                        }
                    }
                    if (apkUrl == null) return null // release exists but has no APK
                    ReleaseInfo(
                        version = tag.removePrefix("v"),
                        tagName = tag,
                        apkUrl = apkUrl,
                        htmlUrl = obj.optString("html_url", ""),
                        notes = notes,
                    )
                }
                else -> error("HTTP ${connection.responseCode}")
            }
        } finally {
            connection.disconnect()
        }
    }

    /** True when [remote] (e.g. "1.2.0") is newer than [current] (e.g. "1.1.0"). */
    fun isNewer(remote: String, current: String): Boolean {
        val r = parseVersion(remote)
        val c = parseVersion(current)
        for (i in 0 until 3) {
            if (r[i] != c[i]) return r[i] > c[i]
        }
        return false
    }

    private fun parseVersion(v: String): IntArray = IntArray(3) { i ->
        v.removePrefix("v").split('.').getOrNull(i)?.filter { it.isDigit() }?.toIntOrNull() ?: 0
    }

    /**
     * Downloads the release APK to the app's files directory (visible to the
     * FileProvider used for installation) and then asks the system installer
     * to install it. Progress is published through [downloadProgress].
     */
    fun downloadAndInstall(info: ReleaseInfo) {
        scope.launch {
            try {
                android.util.Log.d("LemonUI", "Update download starting: ${info.apkUrl}")
                val dir = File(context.filesDir, "updates").apply { mkdirs() }
                val target = File(dir, "LEMON-${info.tagName}.apk")
                if (target.exists()) target.delete()

                val connection = URL(info.apkUrl).openConnection() as HttpURLConnection
                connection.connectTimeout = 20_000
                connection.readTimeout = 60_000
                connection.setRequestProperty("User-Agent", "LemonManualsApp/${BuildConfig.VERSION_NAME} (Android)")
                connection.connect()
                if (connection.responseCode !in 200..299) {
                    _state.value = State.Failed("Could not download the update (HTTP ${connection.responseCode})")
                    connection.disconnect()
                    return@launch
                }
                val total = connection.contentLengthLong.coerceAtLeast(1)
                var downloaded = 0L
                connection.inputStream.use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            downloaded += read
                            output.write(buffer, 0, read)
                            _downloadProgress.value = (downloaded.toFloat() / total)
                        }
                    }
                }
                connection.disconnect()
                android.util.Log.d("LemonUI", "Update download complete: $downloaded bytes -> ${target.absolutePath}")

                // Hand the APK to the system installer. Android requires the
                // user to confirm, but everything else is automatic.
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                android.util.Log.d("LemonUI", "Launching package installer for $uri")
                context.startActivity(intent)
                _downloadProgress.value = null
                _state.value = State.Idle
            } catch (e: Exception) {
                android.util.Log.e("LemonUI", "Update download/install failed", e)
                _downloadProgress.value = null
                _state.value = State.Failed("Update download failed - check your connection and try again")
            }
        }
    }
}