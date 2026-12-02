package com.example.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

object ApkShareHelper {
    fun shareInstalledApk(context: Context): Result<Unit> = runCatching {
        val sourceApk = File(context.applicationInfo.sourceDir)
        val exportDir = File(context.cacheDir, "apks").apply { mkdirs() }
        val targetApk = File(exportDir, "LudoLink.apk")
        sourceApk.copyTo(targetApk, overwrite = true)

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            targetApk
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "LudoLink Offline Multiplayer APK")
            putExtra(Intent.EXTRA_TEXT, "Install LudoLink to play Ludo & Drop 4 offline with real-time chat!")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share LudoLink APK Offline").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
