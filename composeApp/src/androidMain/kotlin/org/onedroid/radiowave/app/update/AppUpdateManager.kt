package org.onedroid.radiowave.app.update

import android.app.DownloadManager
import android.content.BroadcastReceiver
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
import org.json.JSONObject

data class AppUpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val downloadUrl: String
)

object AppUpdateChecker {
    fun check(context: Context): AppUpdateInfo? {
        val connection = (URL("https://api.github.com/repos/me-radio/ME-Radio/releases/latest")
            .openConnection() as HttpURLConnection)
        return try {
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "ME-Radio-Android-Updater")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null

            val release = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val latestCode = release.optString("tag_name").removePrefix("v").toLongOrNull()
                ?: return null
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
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
            if (latestCode <= installedCode) return null

            val assets = release.optJSONArray("assets") ?: return null
            var apkUrl: String? = null
            for (index in 0 until assets.length()) {
                val asset = assets.optJSONObject(index) ?: continue
                if (asset.optString("name") == "ME-Radio.apk") {
                    apkUrl = asset.optString("browser_download_url")
                    break
                }
            }
            val url = apkUrl?.takeIf { it.startsWith("https://github.com/") } ?: return null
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

object PendingApkInstaller {
    private const val PREFS = "me_radio_updates"
    private const val PENDING_APK = "pending_apk_path"

    fun installOrRequestPermission(context: Context, apk: File) {
        if (!apk.isFile || apk.length() == 0L) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(PENDING_APK, apk.absolutePath).apply()
        resumePending(context)
    }

    fun resumePending(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val path = prefs.getString(PENDING_APK, null) ?: return
        val apk = File(path)
        if (!apk.isFile || apk.length() == 0L) {
            prefs.edit().remove(PENDING_APK).apply()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(settingsIntent) }
            return
        }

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
            prefs.edit().remove(PENDING_APK).apply()
        }
    }
}

class UpdateDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
        val completedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
        if (completedId < 0L) return

        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val query = DownloadManager.Query().setFilterById(completedId)
        manager.query(query).use { cursor ->
            if (!cursor.moveToFirst()) return
            val statusColumn = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
            if (statusColumn < 0 || cursor.getInt(statusColumn) != DownloadManager.STATUS_SUCCESSFUL) return
        }

        val apk = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
            "ME-Radio-update.apk"
        )
        PendingApkInstaller.installOrRequestPermission(context, apk)
    }
}


class UpdateInstalledReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        // Android sends this only after the package update has completed successfully.
        val apk = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
            "ME-Radio-update.apk"
        )
        apk.delete()
        context.getSharedPreferences("me_radio_updates", Context.MODE_PRIVATE)
            .edit()
            .remove("pending_apk_path")
            .apply()
    }
}
