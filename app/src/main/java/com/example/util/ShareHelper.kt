package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * Direct share helper using FileProvider so rendered MP4 videos and 9:16 thumbnails
 * can be shared immediately to TikTok, Facebook, YouTube Shorts, Instagram Reels,
 * Telegram, or the system share sheet without broad storage permissions.
 *
 * Automatically copies post caption + hashtags to the clipboard before launching
 * so creators only need to tap Paste in the destination app.
 */
object ShareHelper {
    const val PKG_TIKTOK_GLOBAL = "com.zhiliaoapp.musically"
    const val PKG_TIKTOK_ASIA = "com.ss.android.ugc.trill"
    const val PKG_FACEBOOK = "com.facebook.katana"
    const val PKG_TELEGRAM = "org.telegram.messenger"
    const val PKG_YOUTUBE = "com.google.android.youtube"
    const val PKG_INSTAGRAM = "com.instagram.android"

    fun copyCaptionToClipboard(context: Context, caption: String, label: String = "NT Recap Caption"): Boolean {
        val trimmed = caption.trim()
        if (trimmed.isEmpty()) return false
        return runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText(label, trimmed))
            true
        }.getOrDefault(false)
    }

    fun shareMediaFile(
        context: Context,
        file: File,
        mimeType: String,
        caption: String = "",
        chooserTitle: String = "Share လုပ်ရန် ရွေးပါ",
        preferredPackages: List<String> = emptyList(),
        autoCopyCaption: Boolean = true
    ): Boolean {
        if (!file.exists() || file.length() <= 0L) return false
        if (autoCopyCaption && caption.isNotBlank()) {
            copyCaptionToClipboard(context, caption)
        }
        return runCatching {
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, file)
            val baseIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, contentUri)
                if (caption.isNotBlank()) {
                    putExtra(Intent.EXTRA_TEXT, caption.trim())
                }
                clipData = ClipData.newRawUri("shared_media", contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            val installedTarget = preferredPackages.firstOrNull { pkg ->
                isPackageInstalled(context, pkg) && canHandleIntent(context, baseIntent, pkg)
            }

            val launchIntent = if (installedTarget != null) {
                Intent(baseIntent).setPackage(installedTarget)
            } else {
                Intent.createChooser(baseIntent, chooserTitle).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    /**
     * Shares both the rendered MP4 video and 9:16 poster thumbnail together in one sheet,
     * while copying the full caption + hashtags to the clipboard automatically.
     */
    fun shareVideoAndThumbnailKit(
        context: Context,
        videoFile: File,
        thumbnailFile: File?,
        caption: String = "",
        chooserTitle: String = "Video + Thumbnail Share လုပ်ရန်"
    ): Boolean {
        if (!videoFile.exists() || videoFile.length() <= 0L) return false
        val validThumb = thumbnailFile?.takeIf { it.exists() && it.length() > 0L }
            ?: return shareMediaFile(context, videoFile, "video/mp4", caption, chooserTitle)

        if (caption.isNotBlank()) {
            copyCaptionToClipboard(context, caption)
        }
        return runCatching {
            val authority = "${context.packageName}.fileprovider"
            val videoUri = FileProvider.getUriForFile(context, authority, videoFile)
            val thumbUri = FileProvider.getUriForFile(context, authority, validThumb)
            val uris = arrayListOf<Uri>(videoUri, thumbUri)
            val clip = ClipData.newRawUri("shared_kit", videoUri).apply {
                addItem(ClipData.Item(thumbUri))
            }
            val sendIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("video/mp4", "image/jpeg"))
                if (caption.isNotBlank()) {
                    putExtra(Intent.EXTRA_TEXT, caption.trim())
                }
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    private fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        }.getOrDefault(false)
    }

    private fun canHandleIntent(context: Context, intent: Intent, packageName: String): Boolean {
        val probe = Intent(intent).setPackage(packageName)
        return context.packageManager.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY).isNotEmpty()
    }
}
