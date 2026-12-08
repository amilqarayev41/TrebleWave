package com.amil.treblewave.data.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.amil.treblewave.MainActivity
import com.amil.treblewave.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class AppUpdateRelease(
    val versionName: String,
    val tagName: String,
    val title: String,
    val changelog: String,
    val apkDownloadUrl: String?,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val releasePageUrl: String
)

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpToDate(val currentVersion: String) : AppUpdateUiState
    data class UpdateAvailable(
        val currentVersion: String,
        val release: AppUpdateRelease,
        val isDownloading: Boolean = false,
        val downloadProgress: Float = 0f,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = release.apkSizeBytes,
        val downloadedApkFile: File? = null,
        val errorMessage: String? = null,
        val needsInstallPermission: Boolean = false
    ) : AppUpdateUiState

    data class CheckFailed(val message: String) : AppUpdateUiState
}

/**
 * Checks GitHub Releases (`amilqarayev41/sono-music`) for newer public releases on app startup
 * or manual request, downloads the release APK directly inside the app with live progress,
 * posts a one-time notification per release, and triggers Android's package installer via FileProvider.
 */
class AppUpdateManager(
    private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    companion object {
        private const val GITHUB_LATEST_RELEASE_URL =
            "https://api.github.com/repos/amilqarayev41/sono-music/releases/latest"
        private const val PREFS_NAME = "treblewave_updater"
        private const val KEY_LAST_NOTIFIED_TAG = "last_notified_tag"
        private const val NOTIFICATION_CHANNEL_ID = "treblewave_app_updates"
        private const val NOTIFICATION_ID = 4201
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val downloadClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val currentVersionName: String
        get() = runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName?.trim().orEmpty().ifEmpty { "1.0.0" }
        }.getOrDefault("1.0.0")

    private val _state = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    val state: StateFlow<AppUpdateUiState> = _state.asStateFlow()

    private val _showUpdateCard = MutableStateFlow(false)
    val showUpdateCard: StateFlow<Boolean> = _showUpdateCard.asStateFlow()

    @Volatile
    private var activeDownloadJob: Job? = null

    /**
     * Queries GitHub's public `/releases/latest` endpoint and compares its tag version against
     * [currentVersionName]. When a newer public release exists, updates [state], shows the
     * in-app update card, and posts a one-time notification for that release.
     */
    suspend fun checkForUpdates(manual: Boolean = false): AppUpdateUiState {
        val current = currentVersionName
        val existing = _state.value
        if (existing is AppUpdateUiState.UpdateAvailable && existing.isDownloading) {
            if (manual) _showUpdateCard.value = true
            return existing
        }

        if (manual) {
            _state.value = AppUpdateUiState.Checking
        }

        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(GITHUB_LATEST_RELEASE_URL)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "TrebleWave-Android/$current")
                    .get()
                    .build()

                val release = okHttpClient.newCall(request).execute().use { response ->
                    if (response.code == 404) {
                        // No public release published yet
                        return@use null
                    }
                    if (!response.isSuccessful) {
                        throw IllegalStateException("GitHub API HTTP ${response.code}")
                    }
                    val bodyStr = response.body?.string().orEmpty()
                    if (bodyStr.isBlank()) return@use null
                    parseLatestRelease(bodyStr)
                }

                if (release != null && isNewerVersion(release.versionName, current)) {
                    val cachedApk = findCachedApk(release)
                    val availableState = AppUpdateUiState.UpdateAvailable(
                        currentVersion = current,
                        release = release,
                        downloadedApkFile = cachedApk,
                        downloadProgress = if (cachedApk != null) 1f else 0f,
                        downloadedBytes = cachedApk?.length() ?: 0L,
                        totalBytes = release.apkSizeBytes.takeIf { it > 0L } ?: (cachedApk?.length() ?: 0L)
                    )
                    _state.value = availableState
                    _showUpdateCard.value = true
                    postOneTimeUpdateNotification(release)
                    availableState
                } else {
                    val upToDate = AppUpdateUiState.UpToDate(current)
                    _state.value = upToDate
                    upToDate
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (manual) {
                    val failed = AppUpdateUiState.CheckFailed(
                        e.localizedMessage ?: "Unable to check for updates"
                    )
                    _state.value = failed
                    failed
                } else {
                    _state.value
                }
            }
        }
    }

    /**
     * Streams the APK asset from [release] into `cacheDir/updates/` with live progress updates
     * and launches Android's package installer automatically on completion.
     */
    suspend fun downloadAndInstallUpdate(release: AppUpdateRelease) {
        val url = release.apkDownloadUrl
        if (url.isNullOrBlank()) {
            openReleaseInBrowser(release.releasePageUrl)
            return
        }

        val current = currentVersionName
        val existingCached = findCachedApk(release)
        if (existingCached != null) {
            _state.value = AppUpdateUiState.UpdateAvailable(
                currentVersion = current,
                release = release,
                isDownloading = false,
                downloadProgress = 1f,
                downloadedBytes = existingCached.length(),
                totalBytes = existingCached.length(),
                downloadedApkFile = existingCached,
                errorMessage = null
            )
            triggerApkInstall(existingCached)
            return
        }

        withContext(Dispatchers.IO) {
            coroutineScope {
                activeDownloadJob = coroutineContext[Job]
                val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
                // Remove stale APKs from previous update attempts
                updatesDir.listFiles()?.forEach { old ->
                    if (old.name != release.apkFileName) {
                        runCatching { old.delete() }
                    }
                }
                val partFile = File(updatesDir, "${release.apkFileName}.part")
                val finalFile = File(updatesDir, release.apkFileName)

                _state.value = AppUpdateUiState.UpdateAvailable(
                    currentVersion = current,
                    release = release,
                    isDownloading = true,
                    downloadProgress = 0f,
                    downloadedBytes = 0L,
                    totalBytes = release.apkSizeBytes,
                    downloadedApkFile = null,
                    errorMessage = null,
                    needsInstallPermission = false
                )

                try {
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", "TrebleWave-Android/$current")
                        .get()
                        .build()

                    downloadClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            throw IllegalStateException("Download failed (HTTP ${resp.code})")
                        }
                        val body = resp.body ?: throw IllegalStateException("Empty APK response")
                        val contentLength = body.contentLength().takeIf { it > 0L }
                            ?: release.apkSizeBytes.takeIf { it > 0L }
                            ?: -1L

                        var downloaded = 0L
                        var lastUiEmitBytes = 0L
                        val buffer = ByteArray(16 * 1024)

                        body.byteStream().use { input ->
                            FileOutputStream(partFile).use { output ->
                                while (true) {
                                    if (!isActive) {
                                        throw CancellationException("Update download cancelled")
                                    }
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    output.write(buffer, 0, read)
                                    downloaded += read

                                    if (downloaded - lastUiEmitBytes >= 65_536L ||
                                        (contentLength > 0L && downloaded >= contentLength)
                                    ) {
                                        lastUiEmitBytes = downloaded
                                        val progress = if (contentLength > 0L) {
                                            (downloaded.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f)
                                        } else {
                                            0f
                                        }
                                        _state.update { st ->
                                            if (st is AppUpdateUiState.UpdateAvailable) {
                                                st.copy(
                                                    isDownloading = true,
                                                    downloadProgress = progress,
                                                    downloadedBytes = downloaded,
                                                    totalBytes = if (contentLength > 0L) contentLength else downloaded
                                                )
                                            } else {
                                                st
                                            }
                                        }
                                    }
                                }
                                output.flush()
                            }
                        }
                    }

                    if (finalFile.exists()) finalFile.delete()
                    if (!partFile.renameTo(finalFile)) {
                        partFile.copyTo(finalFile, overwrite = true)
                        partFile.delete()
                    }

                    _state.update { st ->
                        if (st is AppUpdateUiState.UpdateAvailable) {
                            st.copy(
                                isDownloading = false,
                                downloadProgress = 1f,
                                downloadedBytes = finalFile.length(),
                                totalBytes = finalFile.length(),
                                downloadedApkFile = finalFile,
                                errorMessage = null
                            )
                        } else {
                            st
                        }
                    }

                    withContext(Dispatchers.Main) {
                        triggerApkInstall(finalFile)
                    }
                } catch (e: CancellationException) {
                    runCatching { partFile.delete() }
                    _state.update { st ->
                        if (st is AppUpdateUiState.UpdateAvailable) {
                            st.copy(
                                isDownloading = false,
                                downloadProgress = 0f,
                                downloadedBytes = 0L,
                                errorMessage = null
                            )
                        } else {
                            st
                        }
                    }
                    throw e
                } catch (e: Exception) {
                    runCatching { partFile.delete() }
                    _state.update { st ->
                        if (st is AppUpdateUiState.UpdateAvailable) {
                            st.copy(
                                isDownloading = false,
                                downloadProgress = 0f,
                                downloadedBytes = 0L,
                                errorMessage = e.localizedMessage ?: "Failed to download update"
                            )
                        } else {
                            st
                        }
                    }
                } finally {
                    activeDownloadJob = null
                }
            }
        }
    }

    fun cancelDownload() {
        activeDownloadJob?.cancel()
        activeDownloadJob = null
    }

    /**
     * Launches Android's system package installer for [apkFile], or directs the user to enable
     * "Install unknown apps" permission for TrebleWave on Android 8+ when not yet granted.
     */
    fun triggerApkInstall(apkFile: File): Boolean {
        if (!apkFile.exists() || apkFile.length() <= 0L) return false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            _state.update { st ->
                if (st is AppUpdateUiState.UpdateAvailable) {
                    st.copy(needsInstallPermission = true, errorMessage = null)
                } else {
                    st
                }
            }
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(permIntent) }
            return false
        }

        _state.update { st ->
            if (st is AppUpdateUiState.UpdateAvailable) {
                st.copy(needsInstallPermission = false, errorMessage = null)
            } else {
                st
            }
        }

        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            true
        }.onFailure { err ->
            _state.update { st ->
                if (st is AppUpdateUiState.UpdateAvailable) {
                    st.copy(errorMessage = err.localizedMessage ?: "Unable to launch installer")
                } else {
                    st
                }
            }
        }.getOrDefault(false)
    }

    fun openReleaseInBrowser(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun dismissUpdateCard() {
        _showUpdateCard.value = false
    }

    fun reopenUpdateCard() {
        if (_state.value is AppUpdateUiState.UpdateAvailable) {
            _showUpdateCard.value = true
        }
    }

    private fun findCachedApk(release: AppUpdateRelease): File? {
        val file = File(File(context.cacheDir, "updates"), release.apkFileName)
        if (!file.exists() || file.length() <= 0L) return null
        if (release.apkSizeBytes > 0L && file.length() != release.apkSizeBytes) {
            return null
        }
        return file
    }

    private fun parseLatestRelease(rawJson: String): AppUpdateRelease? {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return null

        if (root["draft"]?.jsonPrimitive?.booleanOrNull == true) return null
        if (root["prerelease"]?.jsonPrimitive?.booleanOrNull == true) return null

        val tagName = root["tag_name"]?.jsonPrimitive?.contentOrNull?.trim()
            ?.takeIf { it.isNotEmpty() } ?: return null
        val versionName = tagName.removePrefix("v").removePrefix("V").trim()
        val title = root["name"]?.jsonPrimitive?.contentOrNull?.trim()
            ?.takeIf { it.isNotEmpty() } ?: "TrebleWave $tagName"
        val changelog = root["body"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val releasePageUrl = root["html_url"]?.jsonPrimitive?.contentOrNull?.trim()
            ?: "https://github.com/amilqarayev41/sono-music/releases/latest"

        val assets = root["assets"]?.jsonArray ?: JsonArray(emptyList())
        var apkUrl: String? = null
        var apkName = "TrebleWave-$tagName.apk"
        var apkSize = 0L

        for (entry in assets) {
            val asset = entry as? JsonObject ?: continue
            val name = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val dlUrl = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull
            if (name.endsWith(".apk", ignoreCase = true) && !dlUrl.isNullOrBlank()) {
                apkUrl = dlUrl
                apkName = name
                apkSize = asset["size"]?.jsonPrimitive?.longOrNull ?: 0L
                break
            }
        }

        return AppUpdateRelease(
            versionName = versionName,
            tagName = tagName,
            title = title,
            changelog = changelog,
            apkDownloadUrl = apkUrl,
            apkFileName = apkName,
            apkSizeBytes = apkSize,
            releasePageUrl = releasePageUrl
        )
    }

    private fun postOneTimeUpdateNotification(release: AppUpdateRelease) {
        if (prefs.getString(KEY_LAST_NOTIFIED_TAG, null) == release.tagName) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    NOTIFICATION_CHANNEL_ID,
                    "App Updates",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Notifications when a new public version of TrebleWave is released"
                }
                manager.createNotificationChannel(channel)
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_music_note)
                .setContentTitle("TrebleWave v${release.versionName} is available")
                .setContentText("Tap to see what's new and update directly inside the app.")
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            prefs.edit().putString(KEY_LAST_NOTIFIED_TAG, release.tagName).apply()
        }
    }

    /**
     * Numeric semantic version comparator (`1.0.1 > 1.0.0`, `1.2.0 > 1.1.9`, `2.0 > 1.9.9`).
     */
    internal fun isNewerVersion(remote: String, current: String): Boolean {
        val remoteParts = parseVersionParts(remote)
        val currentParts = parseVersionParts(current)
        if (remoteParts.isEmpty()) return false
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .substringBefore("+")
        return cleaned.split(".")
            .mapNotNull { segment ->
                segment.takeWhile { it.isDigit() }.toIntOrNull()
            }
    }
}
