package com.tombytee.releasefetch.data.download

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.res.AssetFileDescriptor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.FileProvider
import com.tombytee.releasefetch.domain.DownloadItemState
import com.tombytee.releasefetch.domain.DownloadStatus
import java.io.File

sealed interface ApkInstallPreparation {
    data class Ready(val intent: Intent) : ApkInstallPreparation
    data class PermissionRequired(val settingsIntent: Intent) : ApkInstallPreparation
    data class FileUnavailable(val message: String) : ApkInstallPreparation
}

sealed interface ApkDeleteResult {
    data class Completed(val deletedCount: Int, val failedCount: Int) : ApkDeleteResult
    data class RecoverablePermissionRequired(val intentSender: IntentSender) : ApkDeleteResult
}

object ApkInstallHelper {
    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    fun isApkFileName(fileName: String): Boolean {
        return fileName.trim().endsWith(".apk", ignoreCase = true)
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createUnknownAppSourcesIntent(context: Context): Intent {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
        if (context !is Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return intent
    }

    fun prepareInstall(
        context: Context,
        item: DownloadItemState,
        canInstallOverride: Boolean? = null,
    ): ApkInstallPreparation {
        if (item.status != DownloadStatus.SUCCESSFUL) {
            return ApkInstallPreparation.FileUnavailable("Download has not completed yet.")
        }
        val localUriString = item.localUri
        if (localUriString.isNullOrBlank()) {
            return ApkInstallPreparation.FileUnavailable(
                "Downloaded APK location is unavailable. Please download it again.",
            )
        }

        return prepareInstallForUri(
            context = context,
            uriString = localUriString,
            canInstallOverride = canInstallOverride,
        )
    }

    fun prepareInstallForUri(
        context: Context,
        uriString: String,
        canInstallOverride: Boolean? = null,
    ): ApkInstallPreparation {
        val installUri = resolveInstallableApkUri(context, uriString)
            ?: return ApkInstallPreparation.FileUnavailable(
                "Downloaded APK file could not be found. Please download it again.",
            )

        val hasInstallPermission = canInstallOverride ?: canRequestPackageInstalls(context)
        if (!hasInstallPermission) {
            return ApkInstallPreparation.PermissionRequired(
                settingsIntent = createUnknownAppSourcesIntent(context),
            )
        }

        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(installUri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return ApkInstallPreparation.Ready(installIntent)
    }

    fun createShareIntent(
        context: Context,
        uriString: String,
        displayName: String,
    ): Intent? {
        val shareUri = resolveInstallableApkUri(context, uriString) ?: return null
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = APK_MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, displayName)
            clipData = ClipData.newRawUri(displayName, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, "Share $displayName").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun deleteScannedApks(
        context: Context,
        apks: List<ScannedApkFile>,
    ): ApkDeleteResult {
        if (apks.isEmpty()) return ApkDeleteResult.Completed(0, 0)

        val resolver = context.contentResolver
        var deletedCount = 0
        var failedCount = 0
        val pendingRecoverableUris = mutableListOf<Uri>()
        var recoverableSender: IntentSender? = null

        for (apk in apks) {
            var deleted = false

            // 1. Try SAF document deletion if we hold a tree document URI
            val safUri = apk.safUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
                ?: apk.uriString.takeIf { apk.source == ScanSource.SAF_TREE }?.let { runCatching { Uri.parse(it) }.getOrNull() }
            if (safUri != null) {
                val safDeleted = runCatching {
                    DocumentsContract.deleteDocument(resolver, safUri)
                }.getOrDefault(false)
                if (safDeleted) {
                    deleted = true
                }
            }

            // 2. Try MediaStore deletion (handles app-owned MediaStore downloads directly; removes stale rows)
            val mediaUri = apk.mediaStoreUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
                ?: apk.uriString.takeIf { apk.source == ScanSource.MEDIA_STORE }?.let { runCatching { Uri.parse(it) }.getOrNull() }
            if (mediaUri != null) {
                try {
                    val rows = resolver.delete(mediaUri, null, null)
                    if (rows > 0) {
                        deleted = true
                    }
                } catch (sec: SecurityException) {
                    if (!deleted) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                            if (recoverableSender == null) {
                                recoverableSender = sec.userAction.actionIntent.intentSender
                            }
                            pendingRecoverableUris += mediaUri
                        } else {
                            pendingRecoverableUris += mediaUri
                        }
                    }
                } catch (_: Exception) {
                }
            }

            // 3. Try direct File deletion when path is writable (e.g. pre-Q or Robolectric or app-owned direct file)
            val filePath = apk.localFilePath ?: apk.uriString.takeIf { it.startsWith("file://") }?.let {
                runCatching { Uri.parse(it).path }.getOrNull()
            }
            if (!filePath.isNullOrBlank()) {
                val file = File(filePath)
                if (!file.exists()) {
                    deleted = true
                } else if (runCatching { file.delete() }.getOrDefault(false)) {
                    deleted = true
                }
            }

            if (deleted) {
                deletedCount++
            } else {
                failedCount++
            }
        }

        if (failedCount > 0 && pendingRecoverableUris.isNotEmpty()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val deleteRequest = runCatching {
                    MediaStore.createDeleteRequest(resolver, pendingRecoverableUris).intentSender
                }.getOrNull()
                if (deleteRequest != null) {
                    return ApkDeleteResult.RecoverablePermissionRequired(deleteRequest)
                }
            }
            if (recoverableSender != null) {
                return ApkDeleteResult.RecoverablePermissionRequired(recoverableSender)
            }
        }

        return ApkDeleteResult.Completed(deletedCount = deletedCount, failedCount = failedCount)
    }

    fun resolveInstallableApkUri(context: Context, localUriString: String): Uri? {
        val parsed = runCatching { Uri.parse(localUriString) }.getOrNull() ?: return null
        return when (parsed.scheme) {
            "file" -> {
                val path = parsed.path ?: return null
                val file = File(path)
                toFileProviderUriIfValid(context, file)
            }

            "content" -> {
                val resolvedFile = resolveReadableMediaFile(context, parsed)
                if (resolvedFile != null) {
                    val providerUri = toFileProviderUriIfValid(context, resolvedFile)
                    if (providerUri != null) {
                        return providerUri
                    }
                }
                if (isContentUriReadable(context, parsed)) parsed else null
            }

            null -> {
                val file = File(localUriString)
                toFileProviderUriIfValid(context, file)
            }

            else -> null
        }
    }

    private fun toFileProviderUriIfValid(context: Context, file: File): Uri? {
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        return runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
        }.getOrNull()
    }

    fun isApkPresentInReleaseFetchFolder(
        context: Context,
        localUriString: String?,
    ): Boolean {
        if (localUriString.isNullOrBlank()) return false
        val parsed = runCatching { Uri.parse(localUriString) }.getOrNull() ?: return false
        return when (parsed.scheme) {
            "file" -> {
                val path = parsed.path ?: return false
                val file = File(path)
                isFileInReleaseFetchFolder(file) && toFileProviderUriIfValid(context, file) != null
            }

            null -> {
                val file = File(localUriString)
                isFileInReleaseFetchFolder(file) && toFileProviderUriIfValid(context, file) != null
            }

            "content" -> isContentUriInReleaseFetchFolder(context, parsed)

            else -> false
        }
    }

    private fun isFileInReleaseFetchFolder(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() <= 0L) return false
        return file.parentFile?.name.equals(RELEASE_FETCH_FOLDER, ignoreCase = true)
    }

    private fun isContentUriInReleaseFetchFolder(context: Context, contentUri: Uri): Boolean {
        if (DocumentsContract.isDocumentUri(context, contentUri)) {
            return isDocumentUriInReleaseFetchFolder(context, contentUri)
        }

        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DATA)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.MediaColumns.IS_PENDING)
                add(MediaStore.MediaColumns.RELATIVE_PATH)
            }
        }.toTypedArray()

        val cursorRowValid = try {
            context.contentResolver.query(contentUri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use false

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val pendingIdx = cursor.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
                    if (pendingIdx >= 0 && cursor.getInt(pendingIdx) != 0) {
                        return@use false
                    }
                    val relIdx = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                    if (relIdx >= 0) {
                        val relPath = cursor.getString(relIdx)
                        if (!relPath.isNullOrBlank() && !relPath.contains(RELEASE_FETCH_FOLDER, ignoreCase = true)) {
                            return@use false
                        }
                    }
                }

                val dataIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                val rawPath = if (dataIdx >= 0) cursor.getString(dataIdx) else null
                if (!rawPath.isNullOrBlank()) {
                    val file = File(rawPath)
                    if (!file.parentFile?.name.equals(RELEASE_FETCH_FOLDER, ignoreCase = true)) {
                        return@use false
                    }
                    if (file.exists() && file.isFile && file.length() > 0L) {
                        return@use true
                    }
                    val parent = file.parentFile
                    if (parent != null && parent.exists() && parent.canRead() && !file.exists()) {
                        return@use false
                    }
                }

                isContentUriReadable(context, contentUri)
            } ?: false
        } catch (_: Exception) {
            false
        }
        return cursorRowValid
    }

    private fun isDocumentUriInReleaseFetchFolder(context: Context, docUri: Uri): Boolean {
        val docId = runCatching { DocumentsContract.getDocumentId(docUri) }.getOrNull().orEmpty()
        val treeDocId = if (DocumentsContract.isTreeUri(docUri)) {
            runCatching { DocumentsContract.getTreeDocumentId(docUri) }.getOrNull().orEmpty()
        } else {
            ""
        }
        val inExpectedFolder = docId.contains(RELEASE_FETCH_FOLDER, ignoreCase = true) ||
            treeDocId.contains(RELEASE_FETCH_FOLDER, ignoreCase = true)
        if (!inExpectedFolder) return false

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        val hasRow = try {
            context.contentResolver.query(docUri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use false
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val displayName = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                if (!displayName.isNullOrBlank() && !isApkFileName(displayName)) {
                    return@use false
                }
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                if (sizeIdx >= 0 && cursor.getLong(sizeIdx) == 0L) {
                    return@use false
                }
                true
            } ?: false
        } catch (_: Exception) {
            false
        }
        return hasRow && isContentUriReadable(context, docUri)
    }

    private fun resolveReadableMediaFile(context: Context, contentUri: Uri): File? {
        if (DocumentsContract.isDocumentUri(context, contentUri)) {
            return try {
                val docProjection = arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                context.contentResolver.query(contentUri, docProjection, null, null, null)?.use { cursor ->
                    if (!cursor.moveToFirst()) return@use null
                    val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val displayName = if (nameIndex >= 0) cursor.getString(nameIndex) else null
                    findReadablePublicReleaseFetchFile(displayName)
                }
            } catch (_: Exception) {
                null
            }
        }

        val projection = arrayOf(
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.DISPLAY_NAME,
        )
        return try {
            context.contentResolver.query(contentUri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val dataIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                val rawPath = if (dataIndex >= 0) cursor.getString(dataIndex) else null
                if (!rawPath.isNullOrBlank()) {
                    val direct = File(rawPath)
                    if (direct.exists() && direct.isFile && direct.canRead() && direct.length() > 0L) {
                        return@use direct
                    }
                }

                val nameIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val displayName = if (nameIndex >= 0) cursor.getString(nameIndex) else null
                findReadablePublicReleaseFetchFile(displayName)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun findReadablePublicReleaseFetchFile(displayName: String?): File? {
        if (displayName.isNullOrBlank()) return null
        val candidateDirs = listOfNotNull(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                ?.let { File(it, RELEASE_FETCH_FOLDER) },
            Environment.getExternalStorageDirectory()
                ?.let { File(it, "${Environment.DIRECTORY_DOWNLOADS}/$RELEASE_FETCH_FOLDER") },
        )
        for (dir in candidateDirs) {
            val candidate = File(dir, displayName)
            if (candidate.exists() && candidate.isFile && candidate.canRead() && candidate.length() > 0L) {
                return candidate
            }
        }
        return null
    }

    private fun isContentUriReadable(context: Context, uri: Uri): Boolean {
        return try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                when {
                    afd.length > 0L -> true
                    afd.length == AssetFileDescriptor.UNKNOWN_LENGTH -> {
                        val statSize = afd.parcelFileDescriptor.statSize
                        if (statSize > 0L) {
                            true
                        } else if (statSize == 0L) {
                            false
                        } else {
                            afd.createInputStream().use { it.read() != -1 }
                        }
                    }
                    else -> false
                }
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    private const val RELEASE_FETCH_FOLDER = "ReleaseFetch"
}
