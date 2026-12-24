package com.tombytee.releasefetch.ui

import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tombytee.releasefetch.data.download.ApkDeleteResult
import com.tombytee.releasefetch.data.download.ApkInstallHelper
import com.tombytee.releasefetch.data.download.ApkInstallPreparation
import com.tombytee.releasefetch.data.download.ApkLibraryHelper
import com.tombytee.releasefetch.data.download.ApkSortOrder
import com.tombytee.releasefetch.data.download.ApkStorageSummary
import com.tombytee.releasefetch.data.download.DownloadController
import com.tombytee.releasefetch.data.download.FolderAccessState
import com.tombytee.releasefetch.data.download.ScannedApkFile
import com.tombytee.releasefetch.data.local.RepoHistoryRepository
import com.tombytee.releasefetch.data.local.SavedRepoEntity
import com.tombytee.releasefetch.data.remote.GitHubReleaseRepository
import com.tombytee.releasefetch.data.remote.ReleaseAnalyzerDataSource
import com.tombytee.releasefetch.data.remote.ReleaseFetchOutcome
import com.tombytee.releasefetch.domain.AnalyzedRepository
import com.tombytee.releasefetch.domain.AssetClassifier
import com.tombytee.releasefetch.domain.ClassifiedAsset
import com.tombytee.releasefetch.domain.ClassifiedRelease
import com.tombytee.releasefetch.domain.DeviceProfile
import com.tombytee.releasefetch.domain.DeviceSpecReader
import com.tombytee.releasefetch.domain.DownloadItemState
import com.tombytee.releasefetch.domain.DownloadStatus
import com.tombytee.releasefetch.domain.GitHubUrlParser
import com.tombytee.releasefetch.domain.PlatformCategory
import com.tombytee.releasefetch.domain.UrlParseResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
sealed interface AnalysisState {
    @Immutable
    data object Idle : AnalysisState

    @Immutable
    data class Loading(val repoFullName: String) : AnalysisState

    @Immutable
    data class NoReleases(
        val canonicalFullName: String,
        val ownerAvatarUrl: String?,
    ) : AnalysisState

    @Immutable
    data class Ready(
        val repository: AnalyzedRepository,
        val selectedReleaseIndex: Int,
        val activeRelease: ClassifiedRelease,
        val selectedPlatform: PlatformCategory = PlatformCategory.ALL,
        val assetSearchQuery: String = "",
        val showReleaseNotes: Boolean = false,
        val visibleAssetLimit: Int = INITIAL_ASSET_BATCH,
        val hasMoreAssetsToReveal: Boolean = false,
        val isLoadingMoreReleases: Boolean = false,
    ) : AnalysisState

    @Immutable
    data class Error(
        val message: String,
        val attemptedInput: String,
    ) : AnalysisState

    companion object {
        const val INITIAL_ASSET_BATCH = 8
        const val ASSET_BATCH_STEP = 12
    }
}

class ReleaseAnalyzerViewModel(
    private val releaseRepository: ReleaseAnalyzerDataSource,
    private val historyRepository: RepoHistoryRepository,
    private val downloadController: DownloadController,
    val deviceProfile: DeviceProfile = DeviceSpecReader.readCurrentDevice(),
) : ViewModel() {

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _analysisState = MutableStateFlow<AnalysisState>(AnalysisState.Idle)
    val analysisState: StateFlow<AnalysisState> = _analysisState.asStateFlow()

    val isAnalyzing: StateFlow<Boolean> = _analysisState
        .map { it is AnalysisState.Loading }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private var analyzeJob: Job? = null
    private var loadMoreJob: Job? = null
    private var syncApksJob: Job? = null
    private val requestedPages = HashSet<Pair<String, Int>>()

    val pinnedRepos: StateFlow<List<SavedRepoEntity>> = historyRepository.pinnedRepos
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val pinnedRepoNames: StateFlow<Set<String>> = pinnedRepos
        .map { repos -> repos.mapTo(HashSet(repos.size)) { it.fullName } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptySet(),
        )

    val recentRepos: StateFlow<List<SavedRepoEntity>> = historyRepository.recentRepos
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val downloadsByAssetId: StateFlow<Map<Long, DownloadItemState>> =
        downloadController.downloadsByAssetId

    val folderAccessState: StateFlow<FolderAccessState> =
        downloadController.folderAccessState

    private val _apkExistsByAssetId = MutableStateFlow<Map<Long, Boolean>>(emptyMap())
    val apkExistsByAssetId: StateFlow<Map<Long, Boolean>> = _apkExistsByAssetId.asStateFlow()

    private val _folderBannerDismissed = MutableStateFlow(false)
    val folderBannerDismissed: StateFlow<Boolean> = _folderBannerDismissed.asStateFlow()

    private val _apkSearchQuery = MutableStateFlow("")
    val apkSearchQuery: StateFlow<String> = _apkSearchQuery.asStateFlow()

    private val _apkSortOrder = MutableStateFlow(ApkSortOrder.NEWEST)
    val apkSortOrder: StateFlow<ApkSortOrder> = _apkSortOrder.asStateFlow()

    private val _isScanningLibrary = MutableStateFlow(false)
    val isScanningLibrary: StateFlow<Boolean> = _isScanningLibrary.asStateFlow()

    private var libraryScanJob: Job? = null

    val libraryApks: StateFlow<List<ScannedApkFile>> = downloadController.libraryScanState
        .map { it.apks }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val libraryHasSafGrant: StateFlow<Boolean> = downloadController.libraryScanState
        .map { it.hasSafGrant }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    val storageSummary: StateFlow<ApkStorageSummary> = libraryApks
        .map { ApkLibraryHelper.summarizeStorage(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ApkStorageSummary(0, 0L),
        )

    val filteredLibraryApks: StateFlow<List<ScannedApkFile>> = combine(
        libraryApks,
        _apkSearchQuery,
        _apkSortOrder,
    ) { apks, query, sort ->
        ApkLibraryHelper.filterAndSort(apks, query, sort)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    init {
        observeReleaseListRefreshes()
        observeDownloadTransitions()
    }

    val downloadsList: StateFlow<List<DownloadItemState>> = downloadsByAssetId
        .map { map -> map.values.sortedByDescending { it.downloadId } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val activeDownloadsList: StateFlow<List<DownloadItemState>> = downloadsList
        .map { items ->
            items.filter {
                it.status == DownloadStatus.QUEUED ||
                    it.status == DownloadStatus.RUNNING ||
                    it.status == DownloadStatus.PAUSED
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val failedDownloadsList: StateFlow<List<DownloadItemState>> = downloadsList
        .map { items ->
            items.filter { it.status == DownloadStatus.FAILED }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val completedNonApkDownloads: StateFlow<List<DownloadItemState>> = downloadsList
        .map { items ->
            items.filter {
                it.status == DownloadStatus.SUCCESSFUL &&
                    !ApkInstallHelper.isApkFileName(it.fileName)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val activeDownloadCount: StateFlow<Int> = downloadsByAssetId
        .map { map ->
            map.values.count {
                it.status == DownloadStatus.QUEUED ||
                    it.status == DownloadStatus.RUNNING ||
                    it.status == DownloadStatus.PAUSED
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0,
        )

    fun onUrlInputChanged(newValue: String) {
        _urlInput.value = newValue
    }

    fun clearInput() {
        _urlInput.value = ""
    }

    fun resetToHome() {
        analyzeJob?.cancel()
        loadMoreJob?.cancel()
        syncApksJob?.cancel()
        requestedPages.clear()
        _analysisState.value = AnalysisState.Idle
    }

    fun analyzeCurrentInput() {
        analyzeRepository(_urlInput.value)
    }

    fun analyzeRepository(rawInput: String) {
        val trimmed = rawInput.trim()
        _urlInput.value = trimmed

        analyzeJob?.cancel()
        loadMoreJob?.cancel()
        requestedPages.clear()

        when (val parsed = GitHubUrlParser.parse(trimmed)) {
            is UrlParseResult.Error -> {
                _analysisState.value = AnalysisState.Error(
                    message = parsed.message,
                    attemptedInput = trimmed,
                )
            }

            is UrlParseResult.Success -> {
                val identifier = parsed.identifier
                _urlInput.value = identifier.htmlUrl
                _analysisState.value = AnalysisState.Loading(identifier.fullName)

                analyzeJob = viewModelScope.launch {
                    when (val outcome = releaseRepository.analyzeRepository(identifier, deviceProfile)) {
                        is ReleaseFetchOutcome.Success -> {
                            val analyzed = outcome.repository
                            val initialReleaseIndex = analyzed.latestReleaseIndex
                                .coerceIn(0, (analyzed.rawReleases.size - 1).coerceAtLeast(0))
                            val initialRaw = analyzed.rawReleases.getOrNull(initialReleaseIndex) ?: return@launch
                            val activeClassified = analyzed.classifiedCache[initialRaw.id]
                                ?: withContext(Dispatchers.Default) {
                                    AssetClassifier.classifySingleRelease(
                                        raw = initialRaw,
                                        isLatest = initialReleaseIndex == analyzed.latestReleaseIndex,
                                        deviceProfile = deviceProfile,
                                    )
                                }

                            emitReadyPrioritized(
                                repository = analyzed,
                                selectedIndex = initialReleaseIndex,
                                classified = activeClassified,
                            )

                            launch(Dispatchers.IO) {
                                try {
                                    historyRepository.recordAnalysis(
                                        fullName = analyzed.canonicalFullName,
                                        owner = analyzed.identifier.owner,
                                        repoName = analyzed.identifier.repo,
                                        avatarUrl = analyzed.ownerAvatarUrl,
                                        latestTag = activeClassified.tagName,
                                        assetCount = activeClassified.assets.size,
                                        hasReleases = true,
                                    )
                                } catch (c: kotlinx.coroutines.CancellationException) {
                                    throw c
                                } catch (_: Exception) {
                                    // History persistence is best-effort and must not crash analysis
                                }
                            }
                        }

                        is ReleaseFetchOutcome.NoReleases -> {
                            _analysisState.value = AnalysisState.NoReleases(
                                canonicalFullName = outcome.canonicalFullName,
                                ownerAvatarUrl = outcome.ownerAvatarUrl,
                            )

                            launch(Dispatchers.IO) {
                                try {
                                    historyRepository.recordAnalysis(
                                        fullName = outcome.canonicalFullName,
                                        owner = outcome.identifier.owner,
                                        repoName = outcome.identifier.repo,
                                        avatarUrl = outcome.ownerAvatarUrl,
                                        latestTag = null,
                                        assetCount = 0,
                                        hasReleases = false,
                                    )
                                } catch (c: kotlinx.coroutines.CancellationException) {
                                    throw c
                                } catch (_: Exception) {
                                    // History persistence is best-effort and must not crash analysis
                                }
                            }
                        }

                        is ReleaseFetchOutcome.Failure -> {
                            _analysisState.value = AnalysisState.Error(
                                message = outcome.message,
                                attemptedInput = trimmed,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun emitReadyPrioritized(
        repository: AnalyzedRepository,
        selectedIndex: Int,
        classified: ClassifiedRelease,
        selectedPlatform: PlatformCategory = PlatformCategory.ALL,
        assetSearchQuery: String = "",
    ) {
        val totalForPlatform = countMatchingAssets(classified, selectedPlatform, assetSearchQuery)
        val initialLimit = AnalysisState.INITIAL_ASSET_BATCH.coerceAtMost(totalForPlatform)
        _analysisState.value = AnalysisState.Ready(
            repository = repository,
            selectedReleaseIndex = selectedIndex,
            activeRelease = classified,
            selectedPlatform = selectedPlatform,
            assetSearchQuery = assetSearchQuery,
            showReleaseNotes = false,
            visibleAssetLimit = initialLimit,
            hasMoreAssetsToReveal = initialLimit < totalForPlatform,
        )
    }

    private fun observeReleaseListRefreshes() {
        viewModelScope.launch {
            _analysisState
                .map { state ->
                    when (state) {
                        is AnalysisState.Ready -> Triple(
                            state.repository.canonicalFullName,
                            state.activeRelease,
                            state.repository.rawReleases.size,
                        )

                        else -> null
                    }
                }
                .distinctUntilChanged { old, new ->
                    old?.first == new?.first &&
                        old?.second?.id == new?.second?.id &&
                        old?.third == new?.third
                }
                .collect { target ->
                    if (target == null) {
                        syncApksJob?.cancel()
                        _apkExistsByAssetId.value = emptyMap()
                    } else {
                        syncDownloadedApksForRelease(
                            repoFullName = target.first,
                            release = target.second,
                        )
                    }
                }
        }
    }

    private fun observeDownloadTransitions() {
        viewModelScope.launch {
            var previousDownloads: Map<Long, DownloadItemState> = downloadController.downloadsByAssetId.value
            downloadController.downloadsByAssetId.collect { latestDownloads ->
                val completedApkAssetIds = latestDownloads.entries
                    .filter { (assetId, latestItem) ->
                        val prevItem = previousDownloads[assetId]
                        latestItem.status == DownloadStatus.SUCCESSFUL &&
                            prevItem?.status != DownloadStatus.SUCCESSFUL &&
                            ApkInstallHelper.isApkFileName(latestItem.fileName)
                    }
                    .mapTo(HashSet()) { it.key }

                val currentReady = _analysisState.value as? AnalysisState.Ready
                var scannedForCompletedAsset = false
                if (currentReady != null) {
                    val repoFullName = currentReady.repository.canonicalFullName
                    val activeRelease = currentReady.activeRelease
                    val pendingUpdates = HashMap<Long, Boolean>()

                    for (asset in activeRelease.assets) {
                        if (!ApkInstallHelper.isApkFileName(asset.name)) {
                            continue
                        }
                        val prevItem = previousDownloads[asset.id]
                        val latestItem = latestDownloads[asset.id]
                        if (latestItem?.status == DownloadStatus.SUCCESSFUL &&
                            prevItem?.status != DownloadStatus.SUCCESSFUL
                        ) {
                            scannedForCompletedAsset = true
                            pendingUpdates[asset.id] = downloadController.checkApkExists(
                                repoFullName = repoFullName,
                                release = activeRelease,
                                asset = asset,
                            )
                        } else if (
                            (prevItem?.status == DownloadStatus.SUCCESSFUL &&
                                (latestItem == null || latestItem.status == DownloadStatus.FAILED)) ||
                            (latestItem?.status == DownloadStatus.FAILED && prevItem?.status != DownloadStatus.FAILED)
                        ) {
                            if (_apkExistsByAssetId.value[asset.id] != false) {
                                pendingUpdates[asset.id] = false
                            }
                        }
                    }

                    if (pendingUpdates.isNotEmpty()) {
                        val latestReady = _analysisState.value as? AnalysisState.Ready
                        if (latestReady != null &&
                            latestReady.repository.canonicalFullName == repoFullName &&
                            latestReady.activeRelease.id == activeRelease.id
                        ) {
                            _apkExistsByAssetId.value = _apkExistsByAssetId.value + pendingUpdates
                        }
                    }
                }

                if (completedApkAssetIds.isNotEmpty() && !scannedForCompletedAsset) {
                    launch {
                        downloadController.scanApkLibrary()
                    }
                }
                previousDownloads = latestDownloads
            }
        }
    }

    suspend fun checkApkExists(
        repoFullName: String,
        release: ClassifiedRelease,
        asset: ClassifiedAsset,
    ): Boolean {
        val exists = downloadController.checkApkExists(repoFullName, release, asset)
        val latestReady = _analysisState.value as? AnalysisState.Ready
        if (latestReady != null &&
            latestReady.repository.canonicalFullName == repoFullName &&
            latestReady.activeRelease.id == release.id
        ) {
            _apkExistsByAssetId.value = _apkExistsByAssetId.value + (asset.id to exists)
        }
        return exists
    }

    private fun syncDownloadedApksForRelease(
        repoFullName: String,
        release: ClassifiedRelease,
    ) {
        syncApksJob?.cancel()
        syncApksJob = viewModelScope.launch {
            val existenceMap = downloadController.checkReleaseApksExist(repoFullName, release)
            val latestReady = _analysisState.value as? AnalysisState.Ready
            if (latestReady != null &&
                latestReady.repository.canonicalFullName == repoFullName &&
                latestReady.activeRelease.id == release.id
            ) {
                _apkExistsByAssetId.value = existenceMap
            }
        }
    }

    fun refreshDownloadedApkStates() {
        val currentReady = _analysisState.value as? AnalysisState.Ready
        syncApksJob?.cancel()
        syncApksJob = viewModelScope.launch {
            downloadController.refreshTrackedApkStates()
            if (currentReady != null) {
                val existenceMap = downloadController.checkReleaseApksExist(
                    currentReady.repository.canonicalFullName,
                    currentReady.activeRelease,
                )
                val latestReady = _analysisState.value as? AnalysisState.Ready
                if (latestReady != null &&
                    latestReady.repository.canonicalFullName == currentReady.repository.canonicalFullName &&
                    latestReady.activeRelease.id == currentReady.activeRelease.id
                ) {
                    _apkExistsByAssetId.value = existenceMap
                }
            }
        }
    }

    fun dismissFolderAccessPrompt() {
        _folderBannerDismissed.value = true
    }

    fun onSafFolderPicked(treeUri: Uri) {
        viewModelScope.launch {
            val accepted = downloadController.onSafFolderAccessGranted(treeUri)
            if (accepted) {
                _folderBannerDismissed.value = false
                refreshDownloadedApkStates()
            } else {
                _snackbarEvents.tryEmit("Please select the Downloads/ReleaseFetch folder.")
            }
        }
    }

    fun onApkSearchQueryChanged(query: String) {
        _apkSearchQuery.value = query
    }

    fun onApkSortOrderSelected(order: ApkSortOrder) {
        _apkSortOrder.value = order
    }

    fun refreshApkLibrary() {
        libraryScanJob?.cancel()
        libraryScanJob = viewModelScope.launch {
            _isScanningLibrary.value = true
            try {
                downloadController.scanApkLibrary()
                val currentReady = _analysisState.value as? AnalysisState.Ready
                if (currentReady != null) {
                    val existenceMap = downloadController.checkReleaseApksExist(
                        currentReady.repository.canonicalFullName,
                        currentReady.activeRelease,
                    )
                    val latestReady = _analysisState.value as? AnalysisState.Ready
                    if (latestReady != null &&
                        latestReady.repository.canonicalFullName == currentReady.repository.canonicalFullName &&
                        latestReady.activeRelease.id == currentReady.activeRelease.id
                    ) {
                        _apkExistsByAssetId.value = existenceMap
                    }
                }
            } finally {
                _isScanningLibrary.value = false
            }
        }
    }

    fun prepareScannedApkInstall(
        apk: ScannedApkFile,
        activityContext: Context? = null,
    ): ApkInstallPreparation {
        return downloadController.prepareApkInstallForUri(apk.uriString, activityContext)
    }

    fun prepareApkInstallForUri(
        uriString: String,
        activityContext: Context? = null,
    ): ApkInstallPreparation {
        return downloadController.prepareApkInstallForUri(uriString, activityContext)
    }

    fun createScannedApkShareIntent(
        apk: ScannedApkFile,
        activityContext: Context? = null,
    ): Intent? {
        return downloadController.createApkShareIntent(
            uriString = apk.uriString,
            displayName = apk.displayName,
            activityContext = activityContext,
        )
    }

    fun deleteScannedApks(
        apks: List<ScannedApkFile>,
        onRecoverablePermission: (IntentSender) -> Unit,
    ) {
        if (apks.isEmpty()) return
        viewModelScope.launch {
            _isScanningLibrary.value = true
            try {
                when (val result = downloadController.deleteApks(apks)) {
                    is ApkDeleteResult.RecoverablePermissionRequired -> {
                        onRecoverablePermission(result.intentSender)
                    }

                    is ApkDeleteResult.Completed -> {
                        syncReadyReleaseExistence()
                        val msg = when {
                            result.deletedCount > 0 && result.failedCount == 0 ->
                                "Deleted ${result.deletedCount} APK${if (result.deletedCount == 1) "" else "s"}."
                            result.deletedCount > 0 ->
                                "Deleted ${result.deletedCount} APK(s); ${result.failedCount} could not be removed."
                            else ->
                                "Could not delete selected APK${if (apks.size == 1) "" else "s"}. Grant folder access to manage external files."
                        }
                        _snackbarEvents.tryEmit(msg)
                    }
                }
            } finally {
                _isScanningLibrary.value = false
            }
        }
    }

    fun onRecoverableDeleteFinished(granted: Boolean) {
        viewModelScope.launch {
            _isScanningLibrary.value = true
            try {
                downloadController.scanApkLibrary()
                syncReadyReleaseExistence()
                _snackbarEvents.tryEmit(
                    if (granted) "Selected APK(s) deleted." else "Deletion cancelled.",
                )
            } finally {
                _isScanningLibrary.value = false
            }
        }
    }

    private suspend fun syncReadyReleaseExistence() {
        val currentReady = _analysisState.value as? AnalysisState.Ready ?: return
        val existenceMap = downloadController.checkReleaseApksExist(
            currentReady.repository.canonicalFullName,
            currentReady.activeRelease,
        )
        val latestReady = _analysisState.value as? AnalysisState.Ready
        if (latestReady != null &&
            latestReady.repository.canonicalFullName == currentReady.repository.canonicalFullName &&
            latestReady.activeRelease.id == currentReady.activeRelease.id
        ) {
            _apkExistsByAssetId.value = existenceMap
        }
    }

    fun revealMoreAssets() {
        val current = _analysisState.value as? AnalysisState.Ready ?: return
        if (!current.hasMoreAssetsToReveal) return

        val totalForFilter = countMatchingAssets(
            current.activeRelease,
            current.selectedPlatform,
            current.assetSearchQuery,
        )
        val nextLimit = (current.visibleAssetLimit + AnalysisState.ASSET_BATCH_STEP)
            .coerceAtMost(totalForFilter)
        if (nextLimit <= current.visibleAssetLimit) return

        _analysisState.value = current.copy(
            visibleAssetLimit = nextLimit,
            hasMoreAssetsToReveal = nextLimit < totalForFilter,
        )
    }

    fun selectReleaseVersion(index: Int) {
        val current = _analysisState.value as? AnalysisState.Ready ?: return
        val repo = current.repository
        if (index !in repo.rawReleases.indices || index == current.selectedReleaseIndex) return

        val raw = repo.rawReleases[index]
        val cachedClassified = repo.classifiedCache[raw.id]
        if (cachedClassified != null) {
            val keepPlatform = resolvePlatformFilter(current.selectedPlatform, cachedClassified)
            emitReadyPrioritized(
                repository = repo,
                selectedIndex = index,
                classified = cachedClassified,
                selectedPlatform = keepPlatform,
            )
            return
        }

        // Classify the selected release lazily on Dispatchers.Default
        viewModelScope.launch {
            val classified = withContext(Dispatchers.Default) {
                AssetClassifier.classifySingleRelease(
                    raw = raw,
                    isLatest = index == repo.latestReleaseIndex,
                    deviceProfile = deviceProfile,
                )
            }
            val latestState = _analysisState.value as? AnalysisState.Ready ?: return@launch
            if (latestState.repository.canonicalFullName != repo.canonicalFullName) return@launch

            val updatedRepo = latestState.repository.withClassifiedRelease(raw.id, classified)
            (releaseRepository as? GitHubReleaseRepository)?.updateCachedRepository(updatedRepo)

            val keepPlatform = resolvePlatformFilter(latestState.selectedPlatform, classified)
            emitReadyPrioritized(
                repository = updatedRepo,
                selectedIndex = index,
                classified = classified,
                selectedPlatform = keepPlatform,
            )
        }
    }

    fun loadMoreReleases() {
        val current = _analysisState.value as? AnalysisState.Ready ?: return
        val repo = current.repository
        if (!repo.hasMoreReleases || current.isLoadingMoreReleases) return

        val nextPage = repo.currentPage + 1
        val pageKey = repo.canonicalFullName.lowercase() to nextPage
        if (pageKey in requestedPages) return
        requestedPages += pageKey

        loadMoreJob?.cancel()
        _analysisState.value = current.copy(isLoadingMoreReleases = true)

        loadMoreJob = viewModelScope.launch {
            val result = releaseRepository.fetchReleasesPage(repo.identifier, nextPage)
            val latestState = _analysisState.value as? AnalysisState.Ready ?: return@launch
            if (latestState.repository.canonicalFullName != repo.canonicalFullName) return@launch

            result.onSuccess { pageResult ->
                val updatedRepo = withContext(Dispatchers.Default) {
                    val existingIds = latestState.repository.rawReleases.mapTo(HashSet(latestState.repository.rawReleases.size)) { it.id }
                    val newEntries = pageResult.releases.filter { it.id !in existingIds }
                    latestState.repository.copy(
                        rawReleases = latestState.repository.rawReleases + newEntries,
                        currentPage = nextPage,
                        hasMoreReleases = pageResult.hasMoreReleases && newEntries.isNotEmpty(),
                    )
                }
                (releaseRepository as? GitHubReleaseRepository)?.updateCachedRepository(updatedRepo)
                val refreshedState = _analysisState.value as? AnalysisState.Ready ?: return@launch
                if (refreshedState.repository.canonicalFullName != repo.canonicalFullName) return@launch
                val previousCount = refreshedState.repository.rawReleases.size
                _analysisState.value = refreshedState.copy(
                    repository = updatedRepo,
                    isLoadingMoreReleases = false,
                )
                if (updatedRepo.rawReleases.size == previousCount) {
                    syncDownloadedApksForRelease(
                        repoFullName = updatedRepo.canonicalFullName,
                        release = refreshedState.activeRelease,
                    )
                }
            }.onFailure { error ->
                requestedPages -= pageKey
                _analysisState.value = latestState.copy(isLoadingMoreReleases = false)
                _snackbarEvents.tryEmit(error.localizedMessage ?: "Failed to load older releases.")
            }
        }
    }

    private fun countMatchingAssets(
        release: ClassifiedRelease,
        platform: PlatformCategory,
        query: String,
    ): Int {
        val baseList = if (platform == PlatformCategory.ALL) {
            release.assets
        } else {
            release.groupedAssets[platform].orEmpty()
        }
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return baseList.size
        return baseList.count { asset ->
            asset.name.contains(trimmed, ignoreCase = true) ||
                asset.archLabel?.contains(trimmed, ignoreCase = true) == true ||
                asset.fileExtension.contains(trimmed, ignoreCase = true)
        }
    }

    private fun resolvePlatformFilter(
        requested: PlatformCategory,
        release: ClassifiedRelease,
    ): PlatformCategory {
        return if (requested == PlatformCategory.ALL || (release.platformCounts[requested] ?: 0) > 0) {
            requested
        } else {
            PlatformCategory.ALL
        }
    }

    fun selectPlatform(platform: PlatformCategory) {
        val current = _analysisState.value as? AnalysisState.Ready ?: return
        val totalForFilter = countMatchingAssets(
            current.activeRelease,
            platform,
            current.assetSearchQuery,
        )
        val initialLimit = AnalysisState.INITIAL_ASSET_BATCH.coerceAtMost(totalForFilter)
        _analysisState.value = current.copy(
            selectedPlatform = platform,
            visibleAssetLimit = initialLimit,
            hasMoreAssetsToReveal = initialLimit < totalForFilter,
        )
    }

    fun onAssetSearchQueryChanged(query: String) {
        val current = _analysisState.value as? AnalysisState.Ready ?: return
        if (current.assetSearchQuery == query) return
        val totalForFilter = countMatchingAssets(
            current.activeRelease,
            current.selectedPlatform,
            query,
        )
        val initialLimit = AnalysisState.INITIAL_ASSET_BATCH.coerceAtMost(totalForFilter)
        _analysisState.value = current.copy(
            assetSearchQuery = query,
            visibleAssetLimit = initialLimit,
            hasMoreAssetsToReveal = initialLimit < totalForFilter,
        )
    }

    fun toggleReleaseNotes() {
        val current = _analysisState.value as? AnalysisState.Ready ?: return
        _analysisState.value = current.copy(showReleaseNotes = !current.showReleaseNotes)
    }

    fun togglePin(fullName: String, currentlyPinned: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            historyRepository.togglePin(fullName, currentlyPinned)
        }
    }

    fun removeSavedRepo(fullName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            historyRepository.removeRepo(fullName)
        }
    }

    fun clearRecentHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            historyRepository.clearRecentHistory()
        }
    }

    fun downloadAsset(asset: ClassifiedAsset, repoFullName: String) {
        val activeRelease = (_analysisState.value as? AnalysisState.Ready)?.activeRelease
        val result = downloadController.startDownload(
            asset = asset,
            repoFullName = repoFullName,
            releaseId = activeRelease?.id ?: 0L,
            releaseTag = activeRelease?.tagName.orEmpty(),
        )
        result.onSuccess {
            _snackbarEvents.tryEmit("Downloading ${asset.name}…")
        }.onFailure { error ->
            _snackbarEvents.tryEmit(error.localizedMessage ?: "Failed to start download.")
        }
    }

    fun cancelDownload(assetId: Long) {
        downloadController.cancelDownload(assetId)
    }

    fun retryDownload(assetId: Long) {
        val itemName = downloadsByAssetId.value[assetId]?.fileName
        downloadController.retryDownload(assetId)
            .onSuccess {
                if (!itemName.isNullOrBlank()) {
                    _snackbarEvents.tryEmit("Retrying $itemName…")
                }
            }
            .onFailure { error ->
                _snackbarEvents.tryEmit(error.localizedMessage ?: "Failed to retry download.")
            }
    }

    fun clearFailedDownloads() {
        val failedIds = failedDownloadsList.value.map { it.assetId }
        for (assetId in failedIds) {
            dismissDownloadRecord(assetId)
        }
    }

    fun clearCompletedNonApkDownloads() {
        val completedIds = completedNonApkDownloads.value.map { it.assetId }
        for (assetId in completedIds) {
            dismissDownloadRecord(assetId)
        }
    }

    fun openSystemDownloads() {
        if (!downloadController.openSystemDownloads()) {
            _snackbarEvents.tryEmit("Could not open the system Downloads app.")
        }
    }

    fun dismissDownloadRecord(assetId: Long) {
        downloadController.dismissDownloadRecord(assetId)
        if (_apkExistsByAssetId.value[assetId] == true) {
            _apkExistsByAssetId.value = _apkExistsByAssetId.value + (assetId to false)
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return downloadController.canRequestPackageInstalls()
    }

    fun prepareApkInstall(
        assetId: Long,
        activityContext: Context? = null,
    ): ApkInstallPreparation {
        return downloadController.prepareApkInstall(assetId, activityContext)
    }

    class Factory(
        private val releaseRepository: ReleaseAnalyzerDataSource,
        private val historyRepository: RepoHistoryRepository,
        private val downloadController: DownloadController,
        private val deviceProfile: DeviceProfile = DeviceSpecReader.readCurrentDevice(),
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ReleaseAnalyzerViewModel(
                releaseRepository = releaseRepository,
                historyRepository = historyRepository,
                downloadController = downloadController,
                deviceProfile = deviceProfile,
            ) as T
        }
    }
}
