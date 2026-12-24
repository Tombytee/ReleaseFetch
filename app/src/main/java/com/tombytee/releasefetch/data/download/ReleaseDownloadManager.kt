package com.tombytee.releasefetch.data.download

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import com.tombytee.releasefetch.domain.ClassifiedAsset
import com.tombytee.releasefetch.domain.ClassifiedRelease
import com.tombytee.releasefetch.domain.DownloadItemState
import com.tombytee.releasefetch.domain.DownloadStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

private val DefaultGrantedFolderAccessFlow: StateFlow<FolderAccessState> =
    MutableStateFlow<FolderAccessState>(FolderAccessState.Granted).asStateFlow()

private val DefaultLibraryScanFlow: StateFlow<FolderScanResult> =
    MutableStateFlow(FolderScanResult(emptyList(), FolderAccessState.Granted)).asStateFlow()

interface DownloadController {
    val downloadsByAssetId: StateFlow<Map<Long, DownloadItemState>>
    val folderAccessState: StateFlow<FolderAccessState> get() = DefaultGrantedFolderAccessFlow
    val libraryScanState: StateFlow<FolderScanResult> get() = DefaultLibraryScanFlow
    fun startDownload(asset: ClassifiedAsset, repoFullName: String): Result<Long>
    fun startDownload(
        asset: ClassifiedAsset,
        repoFullName: String,
        releaseId: Long,
        releaseTag: String,
    ): Result<Long> = startDownload(asset, repoFullName)
    fun cancelDownload(assetId: Long) {}
    fun retryDownload(assetId: Long): Result<Long> =
        Result.failure(IllegalStateException("Retry unavailable for this download."))
    fun openSystemDownloads(): Boolean
    fun dismissDownloadRecord(assetId: Long)
    fun canRequestPackageInstalls(): Boolean = true
    fun prepareApkInstall(
        assetId: Long,
        activityContext: Context? = null,
    ): ApkInstallPreparation = ApkInstallPreparation.FileUnavailable("Installer unavailable.")
    fun prepareApkInstallForUri(
        uriString: String,
        activityContext: Context? = null,
    ): ApkInstallPreparation = ApkInstallPreparation.FileUnavailable("Installer unavailable.")
    fun createApkShareIntent(
        uriString: String,
        displayName: String,
        activityContext: Context? = null,
    ): Intent? = null
    suspend fun scanApkLibrary(): FolderScanResult = FolderScanResult(emptyList(), FolderAccessState.Granted)
    suspend fun deleteApks(apks: List<ScannedApkFile>): ApkDeleteResult = ApkDeleteResult.Completed(0, 0)
    suspend fun checkApkExists(
        repoFullName: String,
        release: ClassifiedRelease,
        asset: ClassifiedAsset,
    ): Boolean {
        if (!ApkInstallHelper.isApkFileName(asset.name)) return false
        val existing = downloadsByAssetId.value[asset.id]
        return existing?.status == DownloadStatus.SUCCESSFUL &&
            ApkInstallHelper.isApkFileName(existing.fileName)
    }
    suspend fun checkReleaseApksExist(
        repoFullName: String,
        release: ClassifiedRelease,
    ): Map<Long, Boolean> {
        val apkAssets = release.assets.filter { ApkInstallHelper.isApkFileName(it.name) }
        if (apkAssets.isEmpty()) return emptyMap()
        val results = LinkedHashMap<Long, Boolean>(apkAssets.size)
        for (asset in apkAssets) {
            results[asset.id] = checkApkExists(repoFullName, release, asset)
        }
        return results
    }
    suspend fun syncDownloadedApksForRelease(
        repoFullName: String,
        release: ClassifiedRelease,
    ) {
        checkReleaseApksExist(repoFullName, release)
    }
    suspend fun refreshTrackedApkStates() {}
    suspend fun onSafFolderAccessGranted(treeUri: Uri): Boolean = false
}

/**
 * Coordinates background asset downloads through [ReleaseDownloadService] and verifies APK
 * availability directly from `Downloads/ReleaseFetch/` without depending on Room or SharedPreferences.
 */
class ReleaseDownloadManager(
    context: Context,
    private val apkScanner: ReleaseFetchApkScanner = PlatformReleaseFetchApkScanner,
) : DownloadController {
    private val appContext = context.applicationContext

    private val _folderAccessState = MutableStateFlow<FolderAccessState>(FolderAccessState.Unknown)
    override val folderAccessState: StateFlow<FolderAccessState> = _folderAccessState.asStateFlow()

    private val _libraryScanState = MutableStateFlow(
        FolderScanResult(emptyList(), FolderAccessState.Unknown),
    )
    override val libraryScanState: StateFlow<FolderScanResult> = _libraryScanState.asStateFlow()

    override val downloadsByAssetId: StateFlow<Map<Long, DownloadItemState>> =
        DownloadStateStore.downloadsByAssetId

    override fun startDownload(asset: ClassifiedAsset, repoFullName: String): Result<Long> {
        return startDownload(
            asset = asset,
            repoFullName = repoFullName,
            releaseId = 0L,
            releaseTag = "",
        )
    }

    override fun startDownload(
        asset: ClassifiedAsset,
        repoFullName: String,
        releaseId: Long,
        releaseTag: String,
    ): Result<Long> {
        val url = asset.downloadUrl.trim()
        if (!url.startsWith("https://", ignoreCase = true) &&
            !url.startsWith("http://", ignoreCase = true)
        ) {
            return Result.failure(IllegalArgumentException("Unsupported download URL for ${asset.name}."))
        }

        return try {
            val downloadId = DownloadStateStore.nextDownloadId()
            val queuedState = DownloadItemState(
                downloadId = downloadId,
                assetId = asset.id,
                fileName = asset.name,
                repoFullName = repoFullName,
                totalBytes = asset.sizeBytes,
                downloadedBytes = 0L,
                status = DownloadStatus.QUEUED,
                progressPercent = 0,
                isIndeterminate = asset.sizeBytes <= 0L,
                downloadUrl = url,
                releaseId = releaseId,
                releaseTag = releaseTag,
            )
            DownloadStateStore.upsert(queuedState)

            val serviceIntent = ReleaseDownloadService.createStartIntent(
                context = appContext,
                downloadId = downloadId,
                assetId = asset.id,
                fileName = asset.name,
                downloadUrl = url,
                repoFullName = repoFullName,
                totalBytes = asset.sizeBytes,
                releaseId = releaseId,
                releaseTag = releaseTag,
            )
            ContextCompat.startForegroundService(appContext, serviceIntent)
            Result.success(downloadId)
        } catch (e: Exception) {
            DownloadStateStore.update(asset.id) { current ->
                current.copy(
                    status = DownloadStatus.FAILED,
                    errorMessage = e.localizedMessage ?: "Unable to start download service.",
                )
            }
            Result.failure(e)
        }
    }

    override fun cancelDownload(assetId: Long) {
        val existing = DownloadStateStore.get(assetId)
        val isActive = existing != null && (
            existing.status == DownloadStatus.QUEUED ||
                existing.status == DownloadStatus.RUNNING ||
                existing.status == DownloadStatus.PAUSED
            )
        if (isActive) {
            try {
                val cancelIntent = ReleaseDownloadService.createCancelIntent(appContext, assetId)
                appContext.startService(cancelIntent)
            } catch (_: Exception) {
            }
        }
        DownloadStateStore.remove(assetId)
    }

    override fun retryDownload(assetId: Long): Result<Long> {
        val existing = DownloadStateStore.get(assetId)
            ?: return Result.failure(IllegalStateException("Download record not found."))
        val url = existing.downloadUrl?.trim().orEmpty()
        if (!url.startsWith("https://", ignoreCase = true) &&
            !url.startsWith("http://", ignoreCase = true)
        ) {
            return Result.failure(IllegalArgumentException("Download URL unavailable. Retry from the release list."))
        }
        return try {
            val downloadId = DownloadStateStore.nextDownloadId()
            val queuedState = existing.copy(
                downloadId = downloadId,
                downloadedBytes = 0L,
                status = DownloadStatus.QUEUED,
                progressPercent = 0,
                errorMessage = null,
                isIndeterminate = existing.totalBytes <= 0L,
                bytesPerSecond = 0L,
            )
            DownloadStateStore.upsert(queuedState)
            val serviceIntent = ReleaseDownloadService.createStartIntent(
                context = appContext,
                downloadId = downloadId,
                assetId = existing.assetId,
                fileName = existing.fileName,
                downloadUrl = url,
                repoFullName = existing.repoFullName,
                totalBytes = existing.totalBytes,
                releaseId = existing.releaseId,
                releaseTag = existing.releaseTag,
            )
            ContextCompat.startForegroundService(appContext, serviceIntent)
            Result.success(downloadId)
        } catch (e: Exception) {
            DownloadStateStore.update(assetId) { current ->
                current.copy(
                    status = DownloadStatus.FAILED,
                    errorMessage = e.localizedMessage ?: "Unable to restart download service.",
                )
            }
            Result.failure(e)
        }
    }

    override fun openSystemDownloads(): Boolean {
        return try {
            val folder = ReleaseFolderManager.ensureReleaseFetchFolderExists(appContext)
            val uri = if (folder != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val docId = "primary:${Environment.DIRECTORY_DOWNLOADS}/${ReleaseFolderManager.RELEASE_FETCH_FOLDER}"
                    android.provider.DocumentsContract.buildDocumentUri(
                        "com.android.externalstorage.documents",
                        docId,
                    )
                } else {
                    Uri.fromFile(folder)
                }
            } else {
                null
            }

            val intent = if (uri != null) {
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) android.provider.DocumentsContract.Document.MIME_TYPE_DIR else "*/*")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            appContext.startActivity(intent)
            true
        } catch (_: Exception) {
            try {
                val fallbackIntent = Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(fallbackIntent)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    override fun dismissDownloadRecord(assetId: Long) {
        val existing = DownloadStateStore.get(assetId)
        if (existing != null && (
                existing.status == DownloadStatus.QUEUED ||
                    existing.status == DownloadStatus.RUNNING ||
                    existing.status == DownloadStatus.PAUSED
                )
        ) {
            cancelDownload(assetId)
        } else {
            DownloadStateStore.remove(assetId)
        }
    }

    override fun canRequestPackageInstalls(): Boolean {
        return ApkInstallHelper.canRequestPackageInstalls(appContext)
    }

    override fun prepareApkInstall(
        assetId: Long,
        activityContext: Context?,
    ): ApkInstallPreparation {
        val item = DownloadStateStore.get(assetId)
            ?: return ApkInstallPreparation.FileUnavailable(
                "Downloaded APK record was not found. Please download it again.",
            )
        val prep = ApkInstallHelper.prepareInstall(
            context = activityContext ?: appContext,
            item = item,
        )
        if (prep is ApkInstallPreparation.FileUnavailable) {
            DownloadStateStore.remove(assetId)
        }
        return prep
    }

    override fun prepareApkInstallForUri(
        uriString: String,
        activityContext: Context?,
    ): ApkInstallPreparation {
        return ApkInstallHelper.prepareInstallForUri(
            context = activityContext ?: appContext,
            uriString = uriString,
        )
    }

    override fun createApkShareIntent(
        uriString: String,
        displayName: String,
        activityContext: Context?,
    ): Intent? {
        return ApkInstallHelper.createShareIntent(
            context = activityContext ?: appContext,
            uriString = uriString,
            displayName = displayName,
        )
    }

    override suspend fun scanApkLibrary(): FolderScanResult {
        return withContext(Dispatchers.IO) {
            val scanResult = apkScanner.scanReleaseFetchFolder(appContext)
            _folderAccessState.value = scanResult.accessState
            _libraryScanState.value = scanResult
            pruneMissingTrackedApks(scanResult)
            scanResult
        }
    }

    override suspend fun deleteApks(apks: List<ScannedApkFile>): ApkDeleteResult {
        return withContext(Dispatchers.IO) {
            val result = ApkInstallHelper.deleteScannedApks(appContext, apks)
            scanApkLibrary()
            result
        }
    }

    override suspend fun checkApkExists(
        repoFullName: String,
        release: ClassifiedRelease,
        asset: ClassifiedAsset,
    ): Boolean {
        if (!ApkInstallHelper.isApkFileName(asset.name)) return false
        return withContext(Dispatchers.IO) {
            val scanResult = apkScanner.scanReleaseFetchFolder(appContext)
            _folderAccessState.value = scanResult.accessState
            _libraryScanState.value = scanResult
            reconcileAssetWithScan(
                repoFullName = repoFullName,
                release = release,
                asset = asset,
                scannedApks = scanResult.apks,
                metadataCache = HashMap(),
            )
        }
    }

    override suspend fun checkReleaseApksExist(
        repoFullName: String,
        release: ClassifiedRelease,
    ): Map<Long, Boolean> {
        val apkAssets = release.assets.filter { ApkInstallHelper.isApkFileName(it.name) }
        if (apkAssets.isEmpty()) return emptyMap()

        return withContext(Dispatchers.IO) {
            val scanResult = apkScanner.scanReleaseFetchFolder(appContext)
            _folderAccessState.value = scanResult.accessState
            _libraryScanState.value = scanResult

            val metadataCache = HashMap<String, ApkPackageMetadata?>()
            val existenceMap = LinkedHashMap<Long, Boolean>(apkAssets.size)
            for (asset in apkAssets) {
                existenceMap[asset.id] = reconcileAssetWithScan(
                    repoFullName = repoFullName,
                    release = release,
                    asset = asset,
                    scannedApks = scanResult.apks,
                    metadataCache = metadataCache,
                )
            }
            existenceMap
        }
    }

    override suspend fun syncDownloadedApksForRelease(
        repoFullName: String,
        release: ClassifiedRelease,
    ) {
        checkReleaseApksExist(repoFullName, release)
    }

    private fun reconcileAssetWithScan(
        repoFullName: String,
        release: ClassifiedRelease,
        asset: ClassifiedAsset,
        scannedApks: List<ScannedApkFile>,
        metadataCache: MutableMap<String, ApkPackageMetadata?>,
    ): Boolean {
        val inMemory = DownloadStateStore.get(asset.id)
        if (inMemory != null && (
                inMemory.status == DownloadStatus.QUEUED ||
                    inMemory.status == DownloadStatus.RUNNING ||
                    inMemory.status == DownloadStatus.PAUSED
                )
        ) {
            return false
        }

        val matchedApk = ReleaseApkMatcher.findBestMatch(
            context = appContext,
            repoFullName = repoFullName,
            release = release,
            asset = asset,
            scannedApks = scannedApks,
            metadataCache = metadataCache,
        )

        if (matchedApk != null) {
            val resolvedTotal = asset.sizeBytes.takeIf { it > 0L } ?: matchedApk.sizeBytes
            if (inMemory?.status != DownloadStatus.SUCCESSFUL ||
                inMemory.localUri != matchedApk.uriString
            ) {
                DownloadStateStore.upsert(
                    DownloadItemState(
                        downloadId = inMemory?.downloadId ?: DownloadStateStore.nextDownloadId(),
                        assetId = asset.id,
                        fileName = asset.name,
                        repoFullName = repoFullName,
                        totalBytes = resolvedTotal,
                        downloadedBytes = matchedApk.sizeBytes,
                        status = DownloadStatus.SUCCESSFUL,
                        progressPercent = 100,
                        localUri = matchedApk.uriString,
                        errorMessage = null,
                        isIndeterminate = false,
                    )
                )
            }
            return true
        }

        if (inMemory?.status == DownloadStatus.SUCCESSFUL) {
            // Only retain if the specific URI still exists in Downloads/ReleaseFetch
            val stillExists = ApkInstallHelper.isApkPresentInReleaseFetchFolder(
                context = appContext,
                localUriString = inMemory.localUri,
            )
            if (stillExists) {
                return true
            }
            DownloadStateStore.remove(asset.id)
        }
        return false
    }

    override suspend fun refreshTrackedApkStates() {
        withContext(Dispatchers.IO) {
            val scanResult = apkScanner.scanReleaseFetchFolder(appContext)
            _folderAccessState.value = scanResult.accessState
            _libraryScanState.value = scanResult
            pruneMissingTrackedApks(scanResult)
        }
    }

    private fun pruneMissingTrackedApks(scanResult: FolderScanResult) {
        val scannedUris = scanResult.apks.mapTo(HashSet(scanResult.apks.size)) { it.uriString }
        val completedApks = DownloadStateStore.downloadsByAssetId.value.values.filter {
            it.status == DownloadStatus.SUCCESSFUL && ApkInstallHelper.isApkFileName(it.fileName)
        }
        for (item in completedApks) {
            val uri = item.localUri
            val present = !uri.isNullOrBlank() && (
                uri in scannedUris ||
                    ApkInstallHelper.isApkPresentInReleaseFetchFolder(
                        context = appContext,
                        localUriString = uri,
                    )
                )
            if (!present) {
                DownloadStateStore.remove(item.assetId)
            }
        }
    }

    override suspend fun onSafFolderAccessGranted(treeUri: Uri): Boolean {
        return withContext(Dispatchers.IO) {
            val accepted = apkScanner.takePersistableFolderPermission(appContext, treeUri)
            if (accepted) {
                val scanResult = apkScanner.scanReleaseFetchFolder(appContext)
                _folderAccessState.value = scanResult.accessState
                _libraryScanState.value = scanResult
            }
            accepted
        }
    }
}
