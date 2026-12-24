package com.tombytee.releasefetch

import com.tombytee.releasefetch.data.download.ApkDeleteResult
import com.tombytee.releasefetch.data.download.ApkSortOrder
import com.tombytee.releasefetch.data.download.DownloadController
import com.tombytee.releasefetch.data.download.FolderAccessState
import com.tombytee.releasefetch.data.download.FolderScanResult
import com.tombytee.releasefetch.data.download.ScanSource
import com.tombytee.releasefetch.data.download.ScannedApkFile
import com.tombytee.releasefetch.data.local.RepoHistoryRepository
import com.tombytee.releasefetch.data.local.SavedRepoDao
import com.tombytee.releasefetch.data.local.SavedRepoEntity
import com.tombytee.releasefetch.data.remote.ReleaseAnalyzerDataSource
import com.tombytee.releasefetch.data.remote.ReleaseFetchOutcome
import com.tombytee.releasefetch.domain.ClassifiedAsset
import com.tombytee.releasefetch.domain.DeviceProfile
import com.tombytee.releasefetch.domain.DownloadItemState
import com.tombytee.releasefetch.domain.DownloadStatus
import com.tombytee.releasefetch.domain.PlatformCategory
import com.tombytee.releasefetch.domain.RawRelease
import com.tombytee.releasefetch.domain.RawReleaseAsset
import com.tombytee.releasefetch.domain.AnalyzedRepository
import com.tombytee.releasefetch.domain.RepoIdentifier
import com.tombytee.releasefetch.ui.AnalysisState
import com.tombytee.releasefetch.ui.ReleaseAnalyzerViewModel
import com.tombytee.releasefetch.ui.components.DashboardListRow
import com.tombytee.releasefetch.ui.components.buildDashboardRows
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReleaseAnalyzerViewModelLibraryTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `active downloads track speed and cancellation and failed downloads stay separate`() = runTest(testDispatcher) {
        val controller = FakeDownloadController()
        val viewModel = createViewModel(controller)

        val collectors = startLibraryCollectors(viewModel)
        advanceUntilIdle()

        controller.emitDownloads(
            mapOf(
                10L to DownloadItemState(
                    downloadId = 1L,
                    assetId = 10L,
                    fileName = "app-arm64.apk",
                    repoFullName = "acme/app",
                    totalBytes = 10_000_000L,
                    downloadedBytes = 5_000_000L,
                    status = DownloadStatus.RUNNING,
                    progressPercent = 50,
                    bytesPerSecond = 2_000_000L,
                ),
                20L to DownloadItemState(
                    downloadId = 2L,
                    assetId = 20L,
                    fileName = "broken.apk",
                    repoFullName = "acme/app",
                    totalBytes = 4_000_000L,
                    downloadedBytes = 1_000_000L,
                    status = DownloadStatus.FAILED,
                    progressPercent = 25,
                    errorMessage = "Network reset",
                ),
            ),
        )
        advanceUntilIdle()

        assertEquals(1, viewModel.activeDownloadCount.value)
        assertEquals(listOf(10L), viewModel.activeDownloadsList.value.map { it.assetId })
        assertEquals(2_000_000L, viewModel.activeDownloadsList.value.first().bytesPerSecond)
        assertEquals(listOf(20L), viewModel.failedDownloadsList.value.map { it.assetId })

        viewModel.cancelDownload(10L)
        advanceUntilIdle()

        assertEquals(0, viewModel.activeDownloadCount.value)
        assertTrue(viewModel.activeDownloadsList.value.isEmpty())
        assertEquals(listOf(10L), controller.cancelledAssetIds)

        collectors.cancelAll()
    }

    @Test
    fun `completed APK download automatically updates library and storage summary without manual refresh`() = runTest(testDispatcher) {
        val initialManualApk = ScannedApkFile(
            uriString = "content://media/external/downloads/1",
            displayName = "manual-side-loaded.apk",
            sizeBytes = 6_000_000L,
            lastModifiedMs = 1_700_000_000_000L,
            source = ScanSource.MEDIA_STORE,
        )
        val completedDownloadedApk = ScannedApkFile(
            uriString = "content://media/external/downloads/2",
            displayName = "releasefetch-v1.6.apk",
            sizeBytes = 14_000_000L,
            lastModifiedMs = 1_720_000_000_000L,
            source = ScanSource.MEDIA_STORE,
        )

        val controller = FakeDownloadController(
            diskApks = mutableListOf(initialManualApk),
        )
        val viewModel = createViewModel(controller)
        val collectors = startLibraryCollectors(viewModel)

        viewModel.refreshApkLibrary()
        advanceUntilIdle()
        assertEquals(1, viewModel.storageSummary.value.totalCount)
        assertEquals(6_000_000L, viewModel.storageSummary.value.totalBytes)

        // Simulate running download transitioning to SUCCESSFUL and appearing in Downloads/ReleaseFetch/
        controller.emitDownloads(
            mapOf(
                55L to DownloadItemState(
                    downloadId = 10L,
                    assetId = 55L,
                    fileName = "releasefetch-v1.6.apk",
                    repoFullName = "tombytee/releasefetch",
                    totalBytes = 14_000_000L,
                    downloadedBytes = 7_000_000L,
                    status = DownloadStatus.RUNNING,
                    progressPercent = 50,
                    bytesPerSecond = 1_500_000L,
                ),
            ),
        )
        advanceUntilIdle()
        assertEquals(1, viewModel.activeDownloadsList.value.size)

        controller.diskApks.add(completedDownloadedApk)
        controller.emitDownloads(
            mapOf(
                55L to DownloadItemState(
                    downloadId = 10L,
                    assetId = 55L,
                    fileName = "releasefetch-v1.6.apk",
                    repoFullName = "tombytee/releasefetch",
                    totalBytes = 14_000_000L,
                    downloadedBytes = 14_000_000L,
                    status = DownloadStatus.SUCCESSFUL,
                    progressPercent = 100,
                    localUri = completedDownloadedApk.uriString,
                ),
            ),
        )
        advanceUntilIdle()

        assertTrue(viewModel.activeDownloadsList.value.isEmpty())
        assertEquals(2, viewModel.libraryApks.value.size)
        assertEquals(2, viewModel.storageSummary.value.totalCount)
        assertEquals(20_000_000L, viewModel.storageSummary.value.totalBytes)

        collectors.cancelAll()
    }

    @Test
    fun `search sorting refresh and deletion stay synchronized with folder contents`() = runTest(testDispatcher) {
        val apkA = ScannedApkFile(
            uriString = "file:///storage/Downloads/ReleaseFetch/alpha.apk",
            displayName = "alpha.apk",
            sizeBytes = 5_000_000L,
            lastModifiedMs = 1_700_000_000_000L,
            source = ScanSource.DIRECT_FILE,
        )
        val apkB = ScannedApkFile(
            uriString = "file:///storage/Downloads/ReleaseFetch/beta-arm64.apk",
            displayName = "beta-arm64.apk",
            sizeBytes = 18_000_000L,
            lastModifiedMs = 1_720_000_000_000L,
            source = ScanSource.DIRECT_FILE,
        )
        val apkC = ScannedApkFile(
            uriString = "file:///storage/Downloads/ReleaseFetch/gamma.apk",
            displayName = "gamma.apk",
            sizeBytes = 9_000_000L,
            lastModifiedMs = 1_710_000_000_000L,
            source = ScanSource.DIRECT_FILE,
        )

        val controller = FakeDownloadController(
            diskApks = mutableListOf(apkA, apkB, apkC),
        )
        val viewModel = createViewModel(controller)
        val collectors = startLibraryCollectors(viewModel)

        viewModel.refreshApkLibrary()
        advanceUntilIdle()

        val initialNewest = awaitFiltered(viewModel) { it.size == 3 }
        assertEquals(listOf("beta-arm64.apk", "gamma.apk", "alpha.apk"), initialNewest.map { it.displayName })

        viewModel.onApkSortOrderSelected(ApkSortOrder.OLDEST)
        val oldestSorted = awaitFiltered(viewModel) {
            it.map { item -> item.displayName } == listOf("alpha.apk", "gamma.apk", "beta-arm64.apk")
        }
        assertEquals(listOf("alpha.apk", "gamma.apk", "beta-arm64.apk"), oldestSorted.map { it.displayName })

        viewModel.onApkSortOrderSelected(ApkSortOrder.SIZE)
        val sizeSorted = awaitFiltered(viewModel) {
            it.map { item -> item.displayName } == listOf("beta-arm64.apk", "gamma.apk", "alpha.apk")
        }
        assertEquals(listOf("beta-arm64.apk", "gamma.apk", "alpha.apk"), sizeSorted.map { it.displayName })

        viewModel.onApkSearchQueryChanged("arm64")
        val searched = awaitFiltered(viewModel) {
            it.map { item -> item.displayName } == listOf("beta-arm64.apk")
        }
        assertEquals(listOf("beta-arm64.apk"), searched.map { it.displayName })

        viewModel.onApkSearchQueryChanged("")
        viewModel.onApkSortOrderSelected(ApkSortOrder.NAME)
        val byName = awaitFiltered(viewModel) {
            it.map { item -> item.displayName } == listOf("alpha.apk", "beta-arm64.apk", "gamma.apk")
        }
        assertEquals(listOf("alpha.apk", "beta-arm64.apk", "gamma.apk"), byName.map { it.displayName })

        // Delete two APKs (bulk delete path)
        viewModel.deleteScannedApks(listOf(apkA, apkC)) {}
        advanceUntilIdle()

        assertEquals(listOf("beta-arm64.apk"), viewModel.libraryApks.value.map { it.displayName })
        assertEquals(1, viewModel.storageSummary.value.totalCount)
        assertEquals(18_000_000L, viewModel.storageSummary.value.totalBytes)

        // Simulate external manual deletion of remaining APK + refresh
        controller.diskApks.clear()
        viewModel.refreshApkLibrary()
        advanceUntilIdle()

        assertTrue(viewModel.libraryApks.value.isEmpty())
        assertEquals(0, viewModel.storageSummary.value.totalCount)
        assertEquals(0L, viewModel.storageSummary.value.totalBytes)

        collectors.cancelAll()
    }

    @Test
    fun `retryFailedDownload restarts download and clearFailedDownloads removes failed entries`() = runTest(testDispatcher) {
        val controller = FakeDownloadController()
        val viewModel = createViewModel(controller)
        val collectors = startLibraryCollectors(viewModel)

        controller.emitDownloads(
            mapOf(
                31L to DownloadItemState(
                    downloadId = 3L,
                    assetId = 31L,
                    fileName = "app-universal.apk",
                    repoFullName = "acme/app",
                    totalBytes = 8_000_000L,
                    downloadedBytes = 1_200_000L,
                    status = DownloadStatus.FAILED,
                    progressPercent = 15,
                    errorMessage = "Connection timed out",
                    downloadUrl = "https://github.com/acme/app/releases/download/v1.0/app-universal.apk",
                ),
                32L to DownloadItemState(
                    downloadId = 4L,
                    assetId = 32L,
                    fileName = "other-failed.apk",
                    repoFullName = "acme/app",
                    totalBytes = 5_000_000L,
                    downloadedBytes = 0L,
                    status = DownloadStatus.FAILED,
                    progressPercent = 0,
                    errorMessage = "HTTP 404",
                ),
            ),
        )
        advanceUntilIdle()
        assertEquals(2, viewModel.failedDownloadsList.value.size)

        viewModel.retryDownload(31L)
        advanceUntilIdle()
        assertEquals(listOf(31L), controller.retriedAssetIds)
        assertEquals(listOf(32L), viewModel.failedDownloadsList.value.map { it.assetId })

        viewModel.clearFailedDownloads()
        advanceUntilIdle()
        assertTrue(viewModel.failedDownloadsList.value.isEmpty())

        collectors.cancelAll()
    }

    @Test
    fun `asset search query filters release rows by filename or architecture`() = runTest(testDispatcher) {
        val rawRelease = RawRelease(
            id = 500L,
            tagName = "v2.0",
            name = "v2.0",
            publishedAt = "2026-12-01T00:00:00Z",
            isPrerelease = false,
            body = "Changelog",
            assets = listOf(
                RawReleaseAsset(1L, "app-arm64-v8a.apk", "https://example.com/1.apk", 10_000L, 5, null),
                RawReleaseAsset(2L, "app-armeabi-v7a.apk", "https://example.com/2.apk", 9_000L, 4, null),
                RawReleaseAsset(3L, "desktop-win64.exe", "https://example.com/3.exe", 20_000L, 3, null),
                RawReleaseAsset(4L, "desktop-linux.AppImage", "https://example.com/4.AppImage", 22_000L, 2, null),
            ),
        )
        val identifier = RepoIdentifier("acme", "multi")
        val dataSource = object : ReleaseAnalyzerDataSource {
            override suspend fun analyzeRepository(
                identifier: RepoIdentifier,
                deviceProfile: DeviceProfile,
            ): ReleaseFetchOutcome {
                val repo = AnalyzedRepository(
                    identifier = identifier,
                    canonicalFullName = identifier.fullName,
                    ownerAvatarUrl = null,
                    rawReleases = listOf(rawRelease),
                    classifiedCache = emptyMap(),
                )
                return ReleaseFetchOutcome.Success(repo)
            }
        }
        val viewModel = ReleaseAnalyzerViewModel(
            releaseRepository = dataSource,
            historyRepository = RepoHistoryRepository(FakeSavedRepoDao),
            downloadController = FakeDownloadController(),
            deviceProfile = DeviceProfile("arm64-v8a", listOf("arm64-v8a"), "15", 35, "Test"),
        )

        viewModel.analyzeRepository("acme/multi")
        advanceUntilIdle()

        val initial = viewModel.analysisState.value as AnalysisState.Ready
        assertEquals(4, initial.activeRelease.assets.size)

        viewModel.onAssetSearchQueryChanged("win64")
        val afterSearch = viewModel.analysisState.value as AnalysisState.Ready
        assertEquals("win64", afterSearch.assetSearchQuery)
        val filteredRows = buildDashboardRows(
            release = afterSearch.activeRelease,
            selectedPlatform = afterSearch.selectedPlatform,
            visibleAssetLimit = afterSearch.visibleAssetLimit,
            assetSearchQuery = afterSearch.assetSearchQuery,
        )
        val assetItems = filteredRows.filterIsInstance<DashboardListRow.AssetItem>()
        assertEquals(listOf("desktop-win64.exe"), assetItems.map { it.asset.name })
    }

    private fun TestScope.awaitFiltered(
        viewModel: ReleaseAnalyzerViewModel,
        predicate: (List<ScannedApkFile>) -> Boolean,
    ): List<ScannedApkFile> {
        repeat(200) {
            advanceUntilIdle()
            val current = viewModel.filteredLibraryApks.value
            if (predicate(current)) return current
            Thread.sleep(10)
        }
        return viewModel.filteredLibraryApks.value
    }

    private fun TestScope.startLibraryCollectors(viewModel: ReleaseAnalyzerViewModel): CollectorGroup {
        val jobs = listOf(
            launch { viewModel.activeDownloadsList.collect {} },
            launch { viewModel.failedDownloadsList.collect {} },
            launch { viewModel.activeDownloadCount.collect {} },
            launch { viewModel.libraryApks.collect {} },
            launch { viewModel.filteredLibraryApks.collect {} },
            launch { viewModel.storageSummary.collect {} },
        )
        return CollectorGroup(jobs)
    }

    private class CollectorGroup(private val jobs: List<kotlinx.coroutines.Job>) {
        fun cancelAll() {
            jobs.forEach { it.cancel() }
        }
    }

    private fun createViewModel(controller: FakeDownloadController): ReleaseAnalyzerViewModel {
        return ReleaseAnalyzerViewModel(
            releaseRepository = FakeReleaseDataSource,
            historyRepository = RepoHistoryRepository(FakeSavedRepoDao),
            downloadController = controller,
            deviceProfile = DeviceProfile(
                primaryAbi = "arm64-v8a",
                supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
                androidVersion = "15",
                sdkInt = 35,
                deviceModel = "Google Pixel Test",
            ),
        )
    }

    private class FakeDownloadController(
        val diskApks: MutableList<ScannedApkFile> = mutableListOf(),
    ) : DownloadController {
        private val _downloadsByAssetId = MutableStateFlow<Map<Long, DownloadItemState>>(emptyMap())
        override val downloadsByAssetId: StateFlow<Map<Long, DownloadItemState>> = _downloadsByAssetId.asStateFlow()

        private val _libraryScanState = MutableStateFlow(
            FolderScanResult(diskApks.toList(), FolderAccessState.Granted),
        )
        override val libraryScanState: StateFlow<FolderScanResult> = _libraryScanState.asStateFlow()

        val cancelledAssetIds = mutableListOf<Long>()
        val retriedAssetIds = mutableListOf<Long>()

        fun emitDownloads(items: Map<Long, DownloadItemState>) {
            _downloadsByAssetId.value = items
        }

        override fun startDownload(asset: ClassifiedAsset, repoFullName: String): Result<Long> {
            return Result.success(1L)
        }

        override fun cancelDownload(assetId: Long) {
            cancelledAssetIds += assetId
            _downloadsByAssetId.value = _downloadsByAssetId.value - assetId
        }

        override fun retryDownload(assetId: Long): Result<Long> {
            retriedAssetIds += assetId
            val existing = _downloadsByAssetId.value[assetId]
                ?: return Result.failure(IllegalStateException("Missing"))
            _downloadsByAssetId.value = _downloadsByAssetId.value + (
                assetId to existing.copy(
                    status = DownloadStatus.QUEUED,
                    errorMessage = null,
                    progressPercent = 0,
                )
            )
            return Result.success(existing.downloadId + 1L)
        }

        override fun openSystemDownloads(): Boolean = true

        override fun dismissDownloadRecord(assetId: Long) {
            _downloadsByAssetId.value = _downloadsByAssetId.value - assetId
        }

        override suspend fun scanApkLibrary(): FolderScanResult {
            val result = FolderScanResult(diskApks.toList(), FolderAccessState.Granted)
            _libraryScanState.value = result
            return result
        }

        override suspend fun refreshTrackedApkStates() {
            scanApkLibrary()
        }

        override suspend fun deleteApks(apks: List<ScannedApkFile>): ApkDeleteResult {
            val deleteUris = apks.mapTo(HashSet()) { it.uriString }
            val before = diskApks.size
            diskApks.removeAll { it.uriString in deleteUris }
            val removed = before - diskApks.size
            scanApkLibrary()
            return ApkDeleteResult.Completed(deletedCount = removed, failedCount = apks.size - removed)
        }
    }

    private object FakeReleaseDataSource : ReleaseAnalyzerDataSource {
        override suspend fun analyzeRepository(
            identifier: RepoIdentifier,
            deviceProfile: DeviceProfile,
        ): ReleaseFetchOutcome = ReleaseFetchOutcome.Failure("Not used")
    }

    private object FakeSavedRepoDao : SavedRepoDao {
        override fun observePinnedRepos(): Flow<List<SavedRepoEntity>> = flowOf(emptyList())
        override fun observeRecentRepos(): Flow<List<SavedRepoEntity>> = flowOf(emptyList())
        override suspend fun getByFullName(fullName: String): SavedRepoEntity? = null
        override suspend fun upsert(repo: SavedRepoEntity) {}
        override suspend fun setPinned(fullName: String, pinned: Boolean) {}
        override suspend fun deleteByFullName(fullName: String) {}
        override suspend fun clearUnpinnedHistory() {}
    }
}
