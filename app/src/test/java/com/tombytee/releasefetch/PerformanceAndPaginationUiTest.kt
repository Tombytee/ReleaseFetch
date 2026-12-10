package com.tombytee.releasefetch

import android.content.Context
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.tombytee.releasefetch.data.download.DownloadController
import com.tombytee.releasefetch.data.local.AppDatabase
import com.tombytee.releasefetch.data.local.RepoHistoryRepository
import com.tombytee.releasefetch.data.remote.GitHubApiService
import com.tombytee.releasefetch.data.remote.GitHubAssetDto
import com.tombytee.releasefetch.data.remote.GitHubOwnerDto
import com.tombytee.releasefetch.data.remote.GitHubReleaseDto
import com.tombytee.releasefetch.data.remote.GitHubReleaseRepository
import com.tombytee.releasefetch.data.remote.GitHubRepoDto
import com.tombytee.releasefetch.domain.ClassifiedAsset
import com.tombytee.releasefetch.domain.DeviceProfile
import com.tombytee.releasefetch.domain.DownloadItemState
import com.tombytee.releasefetch.domain.DownloadStatus
import com.tombytee.releasefetch.ui.AnalysisState
import com.tombytee.releasefetch.ui.ReleaseAnalyzerViewModel
import com.tombytee.releasefetch.ui.ReleaseFetchScreen
import com.tombytee.releasefetch.ui.components.RepoAnalyzerInputCard
import com.tombytee.releasefetch.ui.theme.ReleaseFetchTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import retrofit2.Response
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PerformanceAndPaginationUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var database: AppDatabase
    private lateinit var historyRepository: RepoHistoryRepository

    private val testDevice = DeviceProfile(
        primaryAbi = "arm64-v8a",
        supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
        androidVersion = "15",
        sdkInt = 35,
        deviceModel = "LowEnd Test Device",
    )

    private var activeViewModel: ReleaseAnalyzerViewModel? = null

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        historyRepository = RepoHistoryRepository(database.savedRepoDao())
    }

    @After
    fun tearDown() {
        activeViewModel?.resetToHome()
        activeViewModel = null
        database.close()
    }

    @Test
    fun `typing in repo url input does not recompose surrounding parent or sibling composables`() {
        val urlFlow = MutableStateFlow("")
        val loadingFlow = MutableStateFlow(false)
        val parentCompositionCount = AtomicInteger(0)

        composeTestRule.setContent {
            ReleaseFetchTheme(dynamicColor = false) {
                parentCompositionCount.incrementAndGet()
                SideEffect {
                    // Observe whether parent recomposes when TextFieldState updates
                }
                RepoAnalyzerInputCard(
                    urlInputFlow = urlFlow,
                    isLoadingFlow = loadingFlow,
                    onUrlInputChanged = { urlFlow.value = it },
                    onPasteClicked = {},
                    onClearClicked = { urlFlow.value = "" },
                    onAnalyzeClicked = {},
                )
            }
        }

        val initialParentCompositions = parentCompositionCount.get()
        assertEquals(1, initialParentCompositions)

        // Type multiple characters — Foundation TextFieldState handles typing locally without parent recomposition
        composeTestRule.onNodeWithTag("repo_url_input").performTextInput("https://github.com/acme/fast-app")
        composeTestRule.waitForIdle()

        assertEquals("https://github.com/acme/fast-app", urlFlow.value)
        assertEquals(1, parentCompositionCount.get())

        // Clear button should appear and clear cleanly
        composeTestRule.onNodeWithTag("clear_url_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals("", urlFlow.value)
        assertEquals(1, parentCompositionCount.get())
    }

    @Test
    fun `five release pagination loads batches on scroll and reuses cache with zero duplicate api calls`() {
        val pageRequests = mutableListOf<Pair<Int, Int>>() // (page, perPage)

        fun dto(number: Int): GitHubReleaseDto = GitHubReleaseDto(
            id = number.toLong(),
            tagName = "v$number.0.0",
            name = "v$number.0.0",
            draft = false,
            prerelease = false,
            publishedAt = "2026-11-10T00:00:00Z",
            body = "Release notes $number",
            assets = listOf(
                GitHubAssetDto(
                    id = number.toLong() * 100L,
                    name = "app-v$number-arm64-v8a.apk",
                    browserDownloadUrl = "https://example.com/v$number.apk",
                    size = 12_000_000L,
                    downloadCount = 25,
                    contentType = "application/vnd.android.package-archive",
                )
            ),
        )

        val apiService = object : GitHubApiService {
            override suspend fun getRepository(owner: String, repo: String): Response<GitHubRepoDto> {
                return Response.success(
                    GitHubRepoDto(1L, repo, "$owner/$repo", GitHubOwnerDto(owner, null))
                )
            }

            override suspend fun getReleases(
                owner: String,
                repo: String,
                perPage: Int,
                page: Int,
                ifNoneMatch: String?,
            ): Response<List<GitHubReleaseDto>> {
                pageRequests += page to perPage
                val items = when (page) {
                    1 -> (12 downTo 8).map(::dto) // 5 releases
                    2 -> (8 downTo 3).map(::dto)  // Includes overlapping id=8 to verify deduplication -> 5 unique new (7..3)
                    3 -> (2 downTo 1).map(::dto)  // Final 2 releases
                    else -> emptyList()
                }
                return Response.success(items)
            }
        }

        val downloadsFlow = MutableStateFlow<Map<Long, DownloadItemState>>(emptyMap())
        val fakeDownloader = object : DownloadController {
            override val downloadsByAssetId: StateFlow<Map<Long, DownloadItemState>> = downloadsFlow
            override fun startDownload(asset: ClassifiedAsset, repoFullName: String) = Result.success(1L)
            override fun openSystemDownloads() = true
            override fun dismissDownloadRecord(assetId: Long) {}
        }

        val repository = GitHubReleaseRepository(apiService)
        val viewModel = ReleaseAnalyzerViewModel(
            releaseRepository = repository,
            historyRepository = historyRepository,
            downloadController = fakeDownloader,
            deviceProfile = testDevice,
        ).also { activeViewModel = it }

        composeTestRule.setContent {
            ReleaseFetchTheme(dynamicColor = false) {
                ReleaseFetchScreen(viewModel = viewModel)
            }
        }

        composeTestRule.onNodeWithTag("repo_url_input").performTextInput("acme/batch5-app")
        composeTestRule.onNodeWithTag("analyze_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            val state = viewModel.analysisState.value as? AnalysisState.Ready
            state != null && state.repository.rawReleases.size == 5
        }

        val initialState = viewModel.analysisState.value as AnalysisState.Ready
        assertEquals(listOf(1 to 5), pageRequests)
        assertTrue(initialState.repository.hasMoreReleases)
        assertEquals(listOf(12L, 11L, 10L, 9L, 8L), initialState.repository.rawReleases.map { it.id })

        // Verify download progress tick updates safely in SnapshotStateMap
        downloadsFlow.value = mapOf(
            1200L to DownloadItemState(
                downloadId = 1L,
                assetId = 1200L,
                fileName = "app-v12-arm64-v8a.apk",
                repoFullName = "acme/batch5-app",
                totalBytes = 12_000_000L,
                downloadedBytes = 6_000_000L,
                status = DownloadStatus.RUNNING,
                progressPercent = 50,
            )
        )
        composeTestRule.waitForIdle()

        // Open VersionPickerSheet and scroll near the bottom of the initial 5 releases -> loads batch 2 (per_page=5)
        composeTestRule.onNodeWithTag("main_release_list")
            .performScrollToNode(hasTestTag("version_switcher_button"))
        composeTestRule.onNodeWithTag("version_switcher_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodes(hasTestTag("version_picker_list")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("version_picker_list")
            .performScrollToNode(hasTestTag("version_option_v8.0.0"))
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            val state = viewModel.analysisState.value as? AnalysisState.Ready
            (state?.repository?.rawReleases?.size ?: 0) >= 10
        }

        val afterPage2 = viewModel.analysisState.value as AnalysisState.Ready
        assertEquals(10, afterPage2.repository.rawReleases.size)
        assertEquals(10, afterPage2.repository.rawReleases.distinctBy { it.id }.size)
        assertTrue(afterPage2.repository.hasMoreReleases)

        // Scroll inside VersionPickerSheet to bottom to trigger page 3 (final 2 releases)
        composeTestRule.onNodeWithTag("version_picker_list")
            .performScrollToNode(hasTestTag("version_option_v3.0.0"))
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            val state = viewModel.analysisState.value as? AnalysisState.Ready
            state != null && state.repository.rawReleases.size == 12 && !state.repository.hasMoreReleases
        }

        val afterPage3 = viewModel.analysisState.value as AnalysisState.Ready
        assertFalse(afterPage3.repository.hasMoreReleases)
        assertEquals(listOf(1 to 5, 2 to 5, 3 to 5), pageRequests)

        // Navigate back home and re-open same repo -> cache serves all 12 releases with ZERO extra network calls
        viewModel.resetToHome()
        composeTestRule.waitForIdle()
        viewModel.analyzeRepository("acme/batch5-app")
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            val state = viewModel.analysisState.value as? AnalysisState.Ready
            state != null && state.repository.rawReleases.size == 12
        }
        assertEquals(3, pageRequests.size)
    }

    @Test
    fun `release version metadata remains intact at 1_7 code 7`() {
        assertEquals("1.7", BuildConfig.VERSION_NAME)
        assertEquals(7, BuildConfig.VERSION_CODE)
    }
}
