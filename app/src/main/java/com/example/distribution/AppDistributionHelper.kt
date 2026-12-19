package com.example.distribution

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object AppDistributionHelper {

    suspend fun shareInstalledApk(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val sourcePath = context.applicationInfo.sourceDir
            val sourceFile = File(sourcePath)
            require(sourceFile.exists() && sourceFile.canRead()) {
                "Installed APK source could not be read on this device."
            }
            val outDir = File(context.cacheDir, "shared_apk").apply { mkdirs() }
            val safeVersion = BuildConfig.VERSION_NAME.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val outFile = File(outDir, "SnakesLadders-v$safeVersion.apk")
            sourceFile.copyTo(outFile, overwrite = true)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )

            withContext(Dispatchers.Main) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/vnd.android.package-archive"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "Snakes & Ladders Ultimate v${BuildConfig.VERSION_NAME} APK")
                    putExtra(
                        Intent.EXTRA_TEXT,
                        "Install Snakes & Ladders Ultimate on Android: tap the APK file and allow 'Install unknown apps' when prompted."
                    )
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val chooser = Intent.createChooser(shareIntent, "Share APK via Bluetooth, WhatsApp, Telegram, or Email").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            }
        }
    }

    fun shareInviteText(
        context: Context,
        roomCode: String? = null,
        apkUrl: String? = null,
        publicPlayerId: String? = null
    ) {
        val message = buildString {
            append("Let's play Snakes & Ladders Ultimate together on Android!\n")
            if (!roomCode.isNullOrBlank()) {
                append("\nRoom Code: $roomCode\n")
            }
            if (!publicPlayerId.isNullOrBlank()) {
                append("My Player ID: $publicPlayerId\n")
            }
            if (!apkUrl.isNullOrBlank() && apkUrl.startsWith("https://")) {
                append("\nDownload Private APK: $apkUrl\n")
                append("(When installing the APK, enable 'Install unknown apps' for your browser or files app.)")
            } else {
                append("\nOpen the app -> Online -> Join by Room Code!")
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Play Snakes & Ladders Ultimate with me")
            putExtra(Intent.EXTRA_TEXT, message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Invite via WhatsApp, Telegram, or Email").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun openHttpsUrl(context: Context, url: String): Boolean {
        val clean = url.trim()
        if (!clean.startsWith("https://")) return false
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clean)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return true
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}
