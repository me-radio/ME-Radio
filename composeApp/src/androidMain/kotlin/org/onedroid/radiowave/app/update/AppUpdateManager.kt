package org.onedroid.radiowave.app.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class AppUpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val downloadUrl: String
)

// Must match versionCodeOffset in composeApp/build.gradle.kts.
internal const val VERSION_CODE_OFFSET = 100_000L

/**
 * Maps a GitHub release tag to the versionCode of its APK.
 *
 * Current releases tag the full versionCode (v100570 -> 100570), which is
 * also what pre-offset updaters (<= 1.559) require: they compare the tag
 * number directly with the downloaded APK versionCode. Legacy tags from
 * the brief offset transition (v563/v568, APK 100563/100568) are mapped by
 * adding the offset.
 */
internal fun releaseTagToVersionCode(tagName: String): Long? {
    val tagNumber = tagName.removePrefix("v").toLongOrNull() ?: return null
    return if (tagNumber < VERSION_CODE_OFFSET) {
        VERSION_CODE_OFFSET + tagNumber
    } else {
        tagNumber
    }
}

/** APK versionCodes accepted for an update announced as [versionCode]. */
internal fun expectedArchiveVersionCodes(versionCode: Long): Set<Long> =
    setOf(versionCode, versionCode - VERSION_CODE_OFFSET)

object AppUpdateChecker {
    suspend fun check(context: Context): AppUpdateInfo? = withContext(Dispatchers.IO) {
        val connection = (URL("https://api.github.com/repos/me-radio/ME-Radio/releases/latest")
            .openConnection() as HttpURLConnection)
        try {
            connection.connectTimeout = 10000
            connection.readTimeout = 10000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "ME-Radio-Android-Updater")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null

            val release = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val latestCode = releaseTagToVersionCode(release.optString("tag_name"))
                ?: return@withContext null
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            val installedCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode.toLong()
            }
            if (latestCode <= installedCode) return@withContext null

            val assets = release.optJSONArray("assets") ?: return@withContext null
            var apkUrl: String? = null
            for (index in 0 until assets.length()) {
                val asset = assets.optJSONObject(index) ?: continue
                if (asset.optString("name") == "ME-Radio.apk") {
                    apkUrl = asset.optString("browser_download_url")
                    break
                }
            }
            val url = apkUrl?.takeIf { it.startsWith("https://github.com/") }
                ?: return@withContext null
            AppUpdateInfo(
                versionCode = latestCode,
                versionName = release.optString("name").ifBlank { "الإصدار $latestCode" },
                downloadUrl = url
            )
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }
}

object AppUpdateDownloader {
    suspend fun download(
        context: Context,
        update: AppUpdateInfo,
        onProgress: (Int) -> Unit
    ): File {
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val targetApk = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
            "ME-Radio-update.apk"
        )
        targetApk.delete()

        val request = DownloadManager.Request(Uri.parse(update.downloadUrl))
            .setTitle("ME Radio - تحديث التطبيق")
            .setDescription("جارٍ تنزيل ${update.versionName}")
            .setMimeType("application/vnd.android.package-archive")
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(
                context,
                Environment.DIRECTORY_DOWNLOADS,
                "ME-Radio-update.apk"
            )
        val downloadId = withContext(Dispatchers.IO) { manager.enqueue(request) }

        while (true) {
            val state = withContext(Dispatchers.IO) {
                manager.query(DownloadManager.Query().setFilterById(downloadId)).use { cursor ->
                    if (!cursor.moveToFirst()) return@use Triple(-1, 0L, 0L)
                    val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    Triple(status, downloaded, total)
                }
            }

            if (state.first == DownloadManager.STATUS_SUCCESSFUL) {
                val apk = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                    "ME-Radio-update.apk"
                )
                if (!apk.isFile || apk.length() == 0L) {
                    throw IllegalStateException("ملف التحديث الذي تم تنزيله غير صالح")
                }
                @Suppress("DEPRECATION")
                val archiveInfo = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
                    ?: throw IllegalStateException("ملف التحديث تالف أو غير صالح")
                val archiveVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    archiveInfo.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    archiveInfo.versionCode.toLong()
                }
                val expectedArchiveVersions =
                    expectedArchiveVersionCodes(update.versionCode)
                if (archiveInfo.packageName != context.packageName ||
                    archiveVersion !in expectedArchiveVersions
                ) {
                    throw IllegalStateException("ملف التحديث لا يطابق إصدار ME Radio المتوقع")
                }
                onProgress(100)
                return apk
            }
            if (state.first == DownloadManager.STATUS_FAILED || state.first == -1) {
                throw IllegalStateException("فشل تنزيل التحديث")
            }
            val percent = if (state.third > 0L) {
                ((state.second * 100L) / state.third).toInt().coerceIn(0, 99)
            } else 0
            onProgress(percent)
            delay(500)
        }
    }
}

object PendingApkInstaller {
    private const val PREFS = "me_radio_updates"
    private const val PENDING_APK = "pending_apk_path"
    private const val AWAITING_PERMISSION = "awaiting_install_permission"

    fun installOrRequestPermission(context: Context, apk: File) {
        if (!apk.isFile || apk.length() == 0L) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(PENDING_APK, apk.absolutePath).apply()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(AWAITING_PERMISSION, true).apply()
            runCatching { context.startActivity(settingsIntent) }
            return
        }
        launchInstaller(context, apk)
    }

    fun resumeAfterPermissionSettings(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(AWAITING_PERMISSION, false)) return
        prefs.edit().remove(AWAITING_PERMISSION).apply()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) return

        val path = prefs.getString(PENDING_APK, null) ?: return
        val apk = File(path)
        if (!apk.isFile || apk.length() == 0L) {
            prefs.edit().remove(PENDING_APK).apply()
            return
        }
        launchInstaller(context, apk)
    }

    private fun launchInstaller(context: Context, apk: File) {
        runCatching {
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apk
            )
            val installIntent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(apkUri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(installIntent)
        }
    }
}

class UpdateInstalledReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val apk = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
            "ME-Radio-update.apk"
        )
        apk.delete()
        context.getSharedPreferences("me_radio_updates", Context.MODE_PRIVATE)
            .edit().remove("pending_apk_path").apply()
    }
}
