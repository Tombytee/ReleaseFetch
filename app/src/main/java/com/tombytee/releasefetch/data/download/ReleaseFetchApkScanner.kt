package com.tombytee.releasefetch.data.download

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.res.AssetFileDescriptor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.tombytee.releasefetch.domain.ClassifiedAsset
import com.tombytee.releasefetch.domain.ClassifiedRelease
import java.io.File
import java.util.Locale

enum class FolderPermissionKind {
    LEGACY_STORAGE,
    SCOPED_SAF_FOLDER,
}

sealed interface FolderAccessState {
    data object Unknown : FolderAccessState
    data object Granted : FolderAccessState
    data class PermissionRequired(val kind: FolderPermissionKind) : FolderAccessState
}

enum class ScanSource {
    MEDIA_STORE,
    SAF_TREE,
    DIRECT_FILE,
}

data class ScannedApkFile(
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val source: ScanSource,
    val localFilePath: String? = null,
    val mediaDownloadUrl: String? = null,
    val mediaRefererUrl: String? = null,
    val safUriString: String? = null,
    val mediaStoreUriString: String? = null,
)

data class ApkPackageMetadata(
    val packageName: String?,
    val versionName: String?,
    val versionCode: Long?,
)

data class FolderScanResult(
    val apks: List<ScannedApkFile>,
    val accessState: FolderAccessState,
    val hasSafGrant: Boolean = false,
)

interface ReleaseFetchApkScanner {
    fun scanReleaseFetchFolder(context: Context): FolderScanResult
    fun takePersistableFolderPermission(context: Context, treeUri: Uri): Boolean = false
    fun checkApkExists(
        context: Context,
        repoFullName: String,
        release: ClassifiedRelease,
        asset: ClassifiedAsset,
    ): Boolean {
        if (!ApkInstallHelper.isApkFileName(asset.name)) return false
        val scanResult = scanReleaseFetchFolder(context)
        return ReleaseApkMatcher.findBestMatch(
            context = context,
            repoFullName = repoFullName,
            release = release,
            asset = asset,
            scannedApks = scanResult.apks,
        ) != null
    }
}

object PlatformReleaseFetchApkScanner : ReleaseFetchApkScanner {
    private const val RELEASE_FETCH_FOLDER = "ReleaseFetch"
    private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

    fun buildInitialDownloadsReleaseFetchUri(context: Context? = null): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val publicDownloads = Environment.getExternalStoragePublicDirectory(
            Environment.DIRECTORY_DOWNLOADS,
        )
        val releaseFetchDir = publicDownloads?.let { File(it, RELEASE_FETCH_FOLDER) }
        val docId = if (releaseFetchDir != null && releaseFetchDir.isDirectory) {
            "primary:${Environment.DIRECTORY_DOWNLOADS}/$RELEASE_FETCH_FOLDER"
        } else {
            "primary:${Environment.DIRECTORY_DOWNLOADS}"
        }
        return DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, docId)
    }

    fun hasLegacyStorageReadPermission(context: Context): Boolean {
        val writeGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        ) == PackageManager.PERMISSION_GRANTED
        val readGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_EXTERNAL_STORAGE,
        ) == PackageManager.PERMISSION_GRANTED
        return writeGranted || readGranted
    }

    override fun takePersistableFolderPermission(context: Context, treeUri: Uri): Boolean {
        val resolver = context.contentResolver
        val flagsToTake = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val tookPermission = runCatching {
            resolver.takePersistableUriPermission(treeUri, flagsToTake)
            true
        }.getOrElse {
            runCatching {
                resolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                true
            }.getOrDefault(false)
        }
        if (!tookPermission && resolver.persistedUriPermissions.none { it.uri == treeUri && it.isReadPermission }) {
            return false
        }

        val resolvedDocId = resolveSafReleaseFetchFolderDocId(context, treeUri)
        if (resolvedDocId == null) {
            runCatching { resolver.releasePersistableUriPermission(treeUri, flagsToTake) }
            runCatching { resolver.releasePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            return false
        }
        return true
    }

    override fun scanReleaseFetchFolder(context: Context): FolderScanResult {
        val mediaStoreApks = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            queryMediaStoreDownloads(context)
        } else {
            emptyList()
        }

        val (hasSafGrant, safApks) = queryPersistedSafTrees(context)

        val publicDownloads = Environment.getExternalStoragePublicDirectory(
            Environment.DIRECTORY_DOWNLOADS,
        )
        val publicReleaseFetchDir = publicDownloads?.let { File(it, RELEASE_FETCH_FOLDER) }
        val externalRootReleaseFetchDir = Environment.getExternalStorageDirectory()?.let {
            File(it, "${Environment.DIRECTORY_DOWNLOADS}/$RELEASE_FETCH_FOLDER")
        }

        val hasLegacyPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
            hasLegacyStorageReadPermission(context)

        val directFileApks = if (hasLegacyPerm) {
            val primary = scanDirectDirectory(publicReleaseFetchDir)
            val secondary = if (externalRootReleaseFetchDir != null &&
                externalRootReleaseFetchDir.absolutePath != publicReleaseFetchDir?.absolutePath
            ) {
                scanDirectDirectory(externalRootReleaseFetchDir)
            } else {
                emptyList()
            }
            primary + secondary
        } else {
            emptyList()
        }

        // Also inspect app-specific Download/ReleaseFetch fallback directory if any pre-Q download used it
        val appSpecificDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?.let { File(it, RELEASE_FETCH_FOLDER) }
        val appSpecificApks = if (appSpecificDir != null &&
            appSpecificDir.absolutePath != publicReleaseFetchDir?.absolutePath &&
            appSpecificDir.absolutePath != externalRootReleaseFetchDir?.absolutePath
        ) {
            scanDirectDirectory(appSpecificDir)
        } else {
            emptyList()
        }

        val merged = mergeScannedApks(mediaStoreApks, directFileApks, safApks, appSpecificApks)

        val accessState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (hasSafGrant || merged.isNotEmpty()) {
                FolderAccessState.Granted
            } else {
                FolderAccessState.PermissionRequired(FolderPermissionKind.SCOPED_SAF_FOLDER)
            }
        } else {
            if (hasLegacyPerm) {
                FolderAccessState.Granted
            } else {
                FolderAccessState.PermissionRequired(FolderPermissionKind.LEGACY_STORAGE)
            }
        }

        return FolderScanResult(
            apks = merged,
            accessState = accessState,
            hasSafGrant = hasSafGrant,
        )
    }

    private fun queryMediaStoreDownloads(context: Context): List<ScannedApkFile> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
        val resolver = context.contentResolver
        val baseUri = MediaStore.Downloads.EXTERNAL_CONTENT_URI

        val fullProjection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.IS_PENDING,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.DownloadColumns.DOWNLOAD_URI,
            MediaStore.DownloadColumns.REFERER_URI,
        )
        val minimalProjection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.IS_PENDING,
            MediaStore.MediaColumns.DATE_MODIFIED,
        )

        val selection = "${MediaStore.MediaColumns.IS_PENDING} = 0 AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf("%$RELEASE_FETCH_FOLDER%")
        val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"

        val cursor = try {
            resolver.query(baseUri, fullProjection, selection, selectionArgs, sortOrder)
        } catch (_: IllegalArgumentException) {
            runCatching {
                resolver.query(baseUri, minimalProjection, selection, selectionArgs, sortOrder)
            }.getOrNull()
        } catch (_: Exception) {
            null
        } ?: return emptyList()

        val results = ArrayList<ScannedApkFile>()
        cursor.use { c ->
            val idIdx = c.getColumnIndex(MediaStore.MediaColumns._ID)
            val nameIdx = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val sizeIdx = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
            val relIdx = c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
            val dataIdx = c.getColumnIndex(MediaStore.MediaColumns.DATA)
            val pendingIdx = c.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
            val modifiedIdx = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
            val downloadUriIdx = c.getColumnIndex(MediaStore.DownloadColumns.DOWNLOAD_URI)
            val refererUriIdx = c.getColumnIndex(MediaStore.DownloadColumns.REFERER_URI)

            while (c.moveToNext()) {
                if (idIdx < 0 || nameIdx < 0) continue
                if (pendingIdx >= 0 && c.getInt(pendingIdx) != 0) continue

                val displayName = c.getString(nameIdx)?.trim().orEmpty()
                if (!ApkInstallHelper.isApkFileName(displayName)) continue

                val relPath = if (relIdx >= 0) c.getString(relIdx) else null
                val dataPath = if (dataIdx >= 0) c.getString(dataIdx) else null
                if (!isReleaseFetchPath(relPath, dataPath)) continue

                val id = c.getLong(idIdx)
                val itemUri = ContentUris.withAppendedId(baseUri, id)

                val fileFromData = dataPath?.takeIf { it.isNotBlank() }?.let { File(it) }
                val readableFile = fileFromData?.takeIf { it.exists() && it.isFile && it.length() > 0L }
                if (readableFile == null) {
                    // If parent directory is directly listable and confirms file is gone, skip stale MediaStore row
                    val parent = fileFromData?.parentFile
                    if (parent != null && parent.exists() && parent.canRead() && !fileFromData.exists()) {
                        continue
                    }
                    if (!isContentUriReadable(context, itemUri)) continue
                }

                val reportedSize = if (sizeIdx >= 0) c.getLong(sizeIdx) else 0L
                val actualSize = readableFile?.length()?.takeIf { it > 0L }
                    ?: reportedSize.takeIf { it > 0L }
                    ?: queryContentUriSize(context, itemUri)
                if (actualSize <= 0L) continue

                val modifiedSec = if (modifiedIdx >= 0) c.getLong(modifiedIdx) else 0L
                val mediaDownloadUrl = if (downloadUriIdx >= 0) c.getString(downloadUriIdx)?.takeIf { it.isNotBlank() } else null
                val mediaRefererUrl = if (refererUriIdx >= 0) c.getString(refererUriIdx)?.takeIf { it.isNotBlank() } else null

                results += ScannedApkFile(
                    uriString = itemUri.toString(),
                    displayName = displayName,
                    sizeBytes = actualSize,
                    lastModifiedMs = if (modifiedSec > 0L) modifiedSec * 1000L else (readableFile?.lastModified() ?: 0L),
                    source = ScanSource.MEDIA_STORE,
                    localFilePath = readableFile?.absolutePath,
                    mediaDownloadUrl = mediaDownloadUrl,
                    mediaRefererUrl = mediaRefererUrl,
                    mediaStoreUriString = itemUri.toString(),
                )
            }
        }
        return results
    }

    private fun queryPersistedSafTrees(context: Context): Pair<Boolean, List<ScannedApkFile>> {
        val resolver = context.contentResolver
        val persisted = runCatching { resolver.persistedUriPermissions }.getOrNull().orEmpty()
            .filter { it.isReadPermission }

        if (persisted.isEmpty()) return false to emptyList()

        var hasValidGrant = false
        val results = ArrayList<ScannedApkFile>()

        for (perm in persisted) {
            val treeUri = perm.uri
            val targetDocId = resolveSafReleaseFetchFolderDocId(context, treeUri) ?: continue
            hasValidGrant = true

            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, targetDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )

            val cursor = try {
                resolver.query(childrenUri, projection, null, null, null)
            } catch (_: Exception) {
                null
            } ?: continue

            cursor.use { c ->
                val docIdIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val sizeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val modifiedIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (c.moveToNext()) {
                    if (docIdIdx < 0 || nameIdx < 0) continue
                    val mime = if (mimeIdx >= 0) c.getString(mimeIdx) else null
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue

                    val displayName = c.getString(nameIdx)?.trim().orEmpty()
                    if (!ApkInstallHelper.isApkFileName(displayName)) continue

                    val docId = c.getString(docIdIdx) ?: continue
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    if (!isContentUriReadable(context, docUri)) continue

                    val reportedSize = if (sizeIdx >= 0) c.getLong(sizeIdx) else 0L
                    val actualSize = reportedSize.takeIf { it > 0L } ?: queryContentUriSize(context, docUri)
                    if (actualSize <= 0L) continue

                    val lastModifiedMs = if (modifiedIdx >= 0) c.getLong(modifiedIdx) else 0L
                    results += ScannedApkFile(
                        uriString = docUri.toString(),
                        displayName = displayName,
                        sizeBytes = actualSize,
                        lastModifiedMs = lastModifiedMs,
                        source = ScanSource.SAF_TREE,
                        safUriString = docUri.toString(),
                    )
                }
            }
        }

        return hasValidGrant to results
    }

    private fun resolveSafReleaseFetchFolderDocId(context: Context, treeUri: Uri): String? {
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return null

        val normalizedDocId = rootDocId.trim().trimEnd('/')
        if (isReleaseFetchDocId(normalizedDocId)) {
            // Confirm document is still reachable
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
            val reachable = runCatching {
                context.contentResolver.query(
                    docUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                    null,
                    null,
                    null,
                )?.use { it.moveToFirst() } ?: false
            }.getOrDefault(false)
            if (reachable) return rootDocId
        }

        // Also verify display name of the selected tree root in case provider uses opaque doc IDs
        val treeRootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        val rootDisplayName = runCatching {
            context.contentResolver.query(
                treeRootDocUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()

        if (rootDisplayName.equals(RELEASE_FETCH_FOLDER, ignoreCase = true)) {
            return rootDocId
        }

        // If user picked Download/Downloads, look for a ReleaseFetch child directory
        val looksLikeDownloads = normalizedDocId.endsWith(":Download", ignoreCase = true) ||
            normalizedDocId.endsWith("/Download", ignoreCase = true) ||
            normalizedDocId.endsWith(":Downloads", ignoreCase = true) ||
            normalizedDocId.endsWith("/Downloads", ignoreCase = true) ||
            rootDisplayName.equals("Download", ignoreCase = true) ||
            rootDisplayName.equals("Downloads", ignoreCase = true)

        if (!looksLikeDownloads) return null

        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        return runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
                val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (c.moveToNext()) {
                    if (idIdx < 0 || nameIdx < 0) continue
                    val name = c.getString(nameIdx)
                    val mime = if (mimeIdx >= 0) c.getString(mimeIdx) else null
                    if (name.equals(RELEASE_FETCH_FOLDER, ignoreCase = true) &&
                        (mime == null || mime == DocumentsContract.Document.MIME_TYPE_DIR)
                    ) {
                        return@use c.getString(idIdx)
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun isReleaseFetchDocId(normalizedDocId: String): Boolean {
        return normalizedDocId.equals(RELEASE_FETCH_FOLDER, ignoreCase = true) ||
            normalizedDocId.endsWith(":$RELEASE_FETCH_FOLDER", ignoreCase = true) ||
            normalizedDocId.endsWith("/$RELEASE_FETCH_FOLDER", ignoreCase = true)
    }

    private fun scanDirectDirectory(dir: File?): List<ScannedApkFile> {
        if (dir == null || !dir.exists() || !dir.isDirectory || !dir.canRead()) {
            return emptyList()
        }
        val files = dir.listFiles() ?: return emptyList()
        val results = ArrayList<ScannedApkFile>()
        for (file in files) {
            if (!file.isFile || !file.canRead()) continue
            val length = file.length()
            if (length <= 0L) continue
            if (!ApkInstallHelper.isApkFileName(file.name)) continue
            results += ScannedApkFile(
                uriString = Uri.fromFile(file).toString(),
                displayName = file.name,
                sizeBytes = length,
                lastModifiedMs = file.lastModified(),
                source = ScanSource.DIRECT_FILE,
                localFilePath = file.absolutePath,
            )
        }
        return results
    }

    private fun mergeScannedApks(vararg groups: List<ScannedApkFile>): List<ScannedApkFile> {
        val mergedByKey = LinkedHashMap<String, ScannedApkFile>()
        for (group in groups) {
            for (item in group) {
                val key = "${item.displayName.lowercase(Locale.ROOT)}|${item.sizeBytes}"
                val existing = mergedByKey[key]
                if (existing == null) {
                    mergedByKey[key] = item
                } else {
                    // Combine richest metadata (localFilePath + mediaDownloadUrl + preferred URI)
                    val preferNewUri = existing.source == ScanSource.SAF_TREE &&
                        item.source != ScanSource.SAF_TREE
                    mergedByKey[key] = ScannedApkFile(
                        uriString = if (preferNewUri) item.uriString else existing.uriString,
                        displayName = existing.displayName,
                        sizeBytes = maxOf(existing.sizeBytes, item.sizeBytes),
                        lastModifiedMs = maxOf(existing.lastModifiedMs, item.lastModifiedMs),
                        source = if (preferNewUri) item.source else existing.source,
                        localFilePath = existing.localFilePath ?: item.localFilePath,
                        mediaDownloadUrl = existing.mediaDownloadUrl ?: item.mediaDownloadUrl,
                        mediaRefererUrl = existing.mediaRefererUrl ?: item.mediaRefererUrl,
                        safUriString = existing.safUriString ?: item.safUriString,
                        mediaStoreUriString = existing.mediaStoreUriString ?: item.mediaStoreUriString,
                    )
                }
            }
        }
        return mergedByKey.values.toList()
    }

    internal fun isReleaseFetchPath(relativePath: String?, dataPath: String?): Boolean {
        val normalizedRel = relativePath
            ?.trim()
            ?.replace('\\', '/')
            ?.trimEnd('/')
        if (!normalizedRel.isNullOrBlank()) {
            return normalizedRel.equals("${Environment.DIRECTORY_DOWNLOADS}/$RELEASE_FETCH_FOLDER", ignoreCase = true) ||
                normalizedRel.equals("Download/$RELEASE_FETCH_FOLDER", ignoreCase = true) ||
                normalizedRel.equals("Downloads/$RELEASE_FETCH_FOLDER", ignoreCase = true) ||
                normalizedRel.equals(RELEASE_FETCH_FOLDER, ignoreCase = true)
        }
        val parentName = dataPath?.takeIf { it.isNotBlank() }?.let { File(it).parentFile?.name }
        return parentName.equals(RELEASE_FETCH_FOLDER, ignoreCase = true)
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

    private fun queryContentUriSize(context: Context, uri: Uri): Long {
        return try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                when {
                    afd.length > 0L -> afd.length
                    afd.parcelFileDescriptor.statSize > 0L -> afd.parcelFileDescriptor.statSize
                    else -> 0L
                }
            } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }
}

object ReleaseApkMatcher {
    private val duplicateSuffixRegex = Regex("^(.*?)(?: \\((\\d+)\\)|-(\\d+))(\\.apk)$", RegexOption.IGNORE_CASE)
    private val semverRegex = Regex("(\\d+\\.\\d+(?:\\.\\d+)*)")

    fun findBestMatch(
        context: Context,
        repoFullName: String,
        release: ClassifiedRelease,
        asset: ClassifiedAsset,
        scannedApks: List<ScannedApkFile>,
        metadataCache: MutableMap<String, ApkPackageMetadata?> = HashMap(),
    ): ScannedApkFile? {
        if (!ApkInstallHelper.isApkFileName(asset.name) || scannedApks.isEmpty()) return null

        val sanitizedExpectedName = PlatformDownloadStorage.sanitizeFileName(asset.name)

        data class Candidate(
            val apk: ScannedApkFile,
            val score: Int,
        )

        val candidates = ArrayList<Candidate>()

        for (apk in scannedApks) {
            val hasMediaUrl = !apk.mediaDownloadUrl.isNullOrBlank()
            val exactUrlMatch = hasMediaUrl &&
                asset.downloadUrl.isNotBlank() &&
                apk.mediaDownloadUrl.equals(asset.downloadUrl, ignoreCase = false)

            // If MediaStore recorded a different source download URL, this file belongs to another release/asset
            if (hasMediaUrl && asset.downloadUrl.isNotBlank() && !exactUrlMatch) {
                continue
            }

            // If MediaStore recorded a GitHub referer URL for a different repo/tag, reject
            val referer = apk.mediaRefererUrl
            if (!referer.isNullOrBlank() && referer.contains("github.com/", ignoreCase = true)) {
                if (!referer.contains(repoFullName, ignoreCase = true)) {
                    continue
                }
                val tagMarker = "/releases/tag/"
                val tagIdx = referer.indexOf(tagMarker, ignoreCase = true)
                if (tagIdx >= 0 && release.tagName.isNotBlank()) {
                    val recordedTag = referer.substring(tagIdx + tagMarker.length).substringBefore('/')
                    if (recordedTag.isNotBlank() && !recordedTag.equals(release.tagName, ignoreCase = true)) {
                        continue
                    }
                }
            }

            val exactNameMatch = apk.displayName.equals(sanitizedExpectedName, ignoreCase = true) ||
                apk.displayName.equals(asset.name.trim(), ignoreCase = true)
            val duplicateVariantMatch = !exactNameMatch && (
                isDuplicateVariant(apk.displayName, sanitizedExpectedName) ||
                    isDuplicateVariant(apk.displayName, asset.name.trim())
                )

            if (!exactUrlMatch && !exactNameMatch && !duplicateVariantMatch) {
                continue
            }

            // Size check prevents generic names like app-release.apk from matching a different release
            if (asset.sizeBytes > 0L && apk.sizeBytes > 0L && apk.sizeBytes != asset.sizeBytes) {
                continue
            }

            // Inspect APK archive metadata when directly readable to reject cross-version mismatches
            val metadata = metadataCache.getOrPut(apk.uriString) {
                readApkPackageMetadata(context, apk)
            }
            val versionComparison = compareReleaseTagAndApkVersion(release.tagName, metadata?.versionName)
            if (versionComparison == VersionComparison.CONFLICT) {
                continue
            }

            var score = 0
            if (exactUrlMatch) score += 1000
            if (versionComparison == VersionComparison.MATCH) score += 200
            if (exactNameMatch) score += 100 else if (duplicateVariantMatch) score += 50
            if (asset.sizeBytes > 0L && apk.sizeBytes == asset.sizeBytes) score += 80
            candidates += Candidate(apk = apk, score = score)
        }

        return candidates.maxWithOrNull(
            compareBy<Candidate> { it.score }
                .thenBy { it.apk.lastModifiedMs },
        )?.apk
    }

    internal fun isDuplicateVariant(candidateName: String, expectedName: String): Boolean {
        val match = duplicateSuffixRegex.matchEntire(candidateName) ?: return false
        val base = match.groupValues[1] + match.groupValues[4]
        return base.equals(expectedName, ignoreCase = true)
    }

    private enum class VersionComparison {
        MATCH,
        CONFLICT,
        UNKNOWN,
    }

    private fun compareReleaseTagAndApkVersion(
        releaseTag: String,
        apkVersionName: String?,
    ): VersionComparison {
        if (releaseTag.isBlank() || apkVersionName.isNullOrBlank()) return VersionComparison.UNKNOWN
        val tagParts = extractVersionParts(releaseTag) ?: return VersionComparison.UNKNOWN
        val apkParts = extractVersionParts(apkVersionName) ?: return VersionComparison.UNKNOWN

        val sharedLen = minOf(tagParts.size, apkParts.size)
        if (sharedLen < 2) return VersionComparison.UNKNOWN

        val prefixMatches = (0 until sharedLen).all { i -> tagParts[i] == apkParts[i] }
        return if (prefixMatches && tagParts.size == apkParts.size) {
            VersionComparison.MATCH
        } else if (prefixMatches) {
            VersionComparison.MATCH
        } else {
            VersionComparison.CONFLICT
        }
    }

    private fun extractVersionParts(raw: String): List<Int>? {
        val match = semverRegex.find(raw) ?: return null
        val parts = match.groupValues[1].split('.').mapNotNull { it.toIntOrNull() }
        return if (parts.size >= 2) parts else null
    }

    private fun readApkPackageMetadata(context: Context, apk: ScannedApkFile): ApkPackageMetadata? {
        val path = apk.localFilePath ?: return null
        val file = File(path)
        if (!file.exists() || !file.isFile || !file.canRead()) return null

        val info: PackageInfo = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    file.absolutePath,
                    PackageManager.PackageInfoFlags.of(0L),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
            }
        } catch (_: Exception) {
            null
        } ?: return null

        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }

        return ApkPackageMetadata(
            packageName = info.packageName,
            versionName = info.versionName,
            versionCode = versionCode,
        )
    }
}
