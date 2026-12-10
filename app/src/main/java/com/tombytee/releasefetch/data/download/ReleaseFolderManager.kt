package com.tombytee.releasefetch.data.download

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import java.io.File

object ReleaseFolderManager {
    const val RELEASE_FETCH_FOLDER = "ReleaseFetch"

    fun ensureReleaseFetchFolderExists(context: Context): File? {
        val publicDownloads = Environment.getExternalStoragePublicDirectory(
            Environment.DIRECTORY_DOWNLOADS,
        )
        if (publicDownloads != null) {
            val publicDir = File(publicDownloads, RELEASE_FETCH_FOLDER)
            val success = publicDir.exists() || publicDir.mkdirs()
            if (success && publicDir.isDirectory) {
                return publicDir
            }
        }

        val externalFilesDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "downloads")
        val fallbackDir = File(externalFilesDir, RELEASE_FETCH_FOLDER)
        val fallbackSuccess = fallbackDir.exists() || fallbackDir.mkdirs()
        if (fallbackSuccess && fallbackDir.isDirectory) {
            return fallbackDir
        }

        return null
    }

    fun verifyAndEnsureFolderOnStartup(context: Context) {
        ensureReleaseFetchFolderExists(context)
    }

    fun verifyAndEnsureFolderOnDownload(context: Context) {
        ensureReleaseFetchFolderExists(context)
    }
}

class AppUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            intent?.action == Intent.ACTION_PACKAGE_REPLACED
        ) {
            ReleaseFolderManager.ensureReleaseFetchFolderExists(context.applicationContext)
        }
    }
}
