package com.example.tvbox.net

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/** 把下载好的 APK 交给系统安装器（FileProvider + ACTION_VIEW）。 */
object ApkInstaller {

    fun apkCacheDir(context: Context): File =
        File(context.cacheDir, "apk").apply { mkdirs() }

    fun install(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            apkFile,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
