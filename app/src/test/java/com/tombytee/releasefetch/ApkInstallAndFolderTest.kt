package com.tombytee.releasefetch

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.tombytee.releasefetch.data.download.ApkInstallHelper
import com.tombytee.releasefetch.data.download.ApkInstallPreparation
import com.tombytee.releasefetch.data.download.DownloadController
import com.tombytee.releasefetch.data.download.DownloadStateStore
import com.tombytee.releasefetch.data.download.FolderAccessState
import com.tombytee.releasefetch.data.download.FolderPermissionKind
import com.tombytee.releasefetch.data.download.FolderScanResult
import com.tombytee.releasefetch.data.download.PlatformDownloadStorage
import com.tombytee.releasefetch.data.download.PlatformReleaseFetchApkScanner
import com.tombytee.releasefetch.data.download.ReleaseDownloadManager
import com.tombytee.releasefetch.data.download.ReleaseFetchApkScanner
import com.tombytee.releasefetch.data.download.ScanSource
import com.tombytee.releasefetch.data.download.ScannedApkFile
import com.tombytee.releasefetch.data.local.AppDatabase
import com.tombytee.releasefetch.data.local.RepoHistoryRepository
import com.tombytee.releasefetch.data.remote.ReleaseAnalyzerDataSource
import com.tombytee.releasefetch.data.remote.ReleaseFetchOutcome
import com.tombytee.releasefetch.data.remote.ReleasesPageResult
import com.tombytee.releasefetch.domain.AssetClassifier
import com.tombytee.releasefetch.domain.ClassifiedAsset
import com.tombytee.releasefetch.domain.ClassifiedRelease
import com.tombytee.releasefetch.domain.DeviceProfile
import com.tombytee.releasefetch.domain.DownloadItemState
import com.tombytee.releasefetch.domain.DownloadStatus
import com.tombytee.releasefetch.domain.RawRelease
import com.tombytee.releasefetch.domain.RawReleaseAsset
import com.tombytee.releasefetch.domain.RepoIdentifier
import com.tombytee.releasefetch.ui.ReleaseAnalyzerViewModel
import com.tombytee.releasefetch.ui.ReleaseFetchScreen
import com.tombytee.releasefetch.ui.theme.ReleaseFetchTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ApkInstallAndFolderTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var app: Application
    private lateinit var database: AppDatabase
    private lateinit var historyRepository: RepoHistoryRepository
    private val createdFiles = mutableListOf<File>()

    private val testDevice = DeviceProfile(
        primaryAbi = "arm64-v8a",
        supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
        androidVersion = "15",
        sdkInt = 35,
        deviceModel = "Test Device",
    )

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        DownloadStateStore.clearAll()
        database = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        historyRepository = RepoHistoryRepository(database.savedRepoDao())
    }

    @After
    fun tearDown() {
        DownloadStateStore.clearAll()
        database.close()
        createdFiles.forEach { file ->
            if (file.exists()) {
                file.delete()
            }
        }
        createdFiles.clear()
        clearFileProviderCacheForTest()
    }

    private fun clearFileProviderCacheForTest() {
        runCatching {
            val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
    }

    private fun releaseFetchPublicDir(): File {
        return File(
            Environment.getExternalStorageDirectory(),
            "${Environment.DIRECTORY_DOWNLOADS}/ReleaseFetch",
        ).apply { mkdirs() }
    }

    @Test
    fun `apk filename helper distinguishes apk from other release assets`() {
        assertTrue(ApkInstallHelper.isApkFileName("termux-app_v0.118.1-arm64-v8a.apk"))
        assertTrue(ApkInstallHelper.isApkFileName("LocalSend-1.15.0.APK "))
        assertFalse(ApkInstallHelper.isApkFileName("localsend-win64.exe"))
        assertFalse(ApkInstallHelper.isApkFileName("app-release.aab"))
        assertFalse(ApkInstallHelper.isApkFileName("source.zip"))
    }

    @Test
    fun `prepareInstall checks unknown sources permission and resolves FileProvider uri without deleting apk`() {
        val releaseFetchDir = releaseFetchPublicDir()
        val apkFile = File(releaseFetchDir, "test-termux.apk").apply {
            writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 1, 2, 3, 4))
        }
        createdFiles += apkFile

        val item = DownloadItemState(
            downloadId = 10L,
            assetId = 55L,
            fileName = "test-termux.apk",
            repoFullName = "termux/termux-app",
            totalBytes = apkFile.length(),
            downloadedBytes = apkFile.length(),
            status = DownloadStatus.SUCCESSFUL,
            progressPercent = 100,
            localUri = apkFile.toURI().toString(),
        )

        val missingPerm = ApkInstallHelper.prepareInstall(
            context = app,
            item = item,
            canInstallOverride = false,
        )
        assertTrue(missingPerm is ApkInstallPreparation.PermissionRequired)
        val settingsIntent = (missingPerm as ApkInstallPreparation.PermissionRequired).settingsIntent
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, settingsIntent.action)
        assertEquals("package:${app.packageName}", settingsIntent.dataString)

        val ready = ApkInstallHelper.prepareInstall(
            context = app,
            item = item,
            canInstallOverride = true,
        )
        assertTrue(ready is ApkInstallPreparation.Ready)
        val installIntent = (ready as ApkInstallPreparation.Ready).intent
        assertEquals(Intent.ACTION_VIEW, installIntent.action)
        assertEquals("application/vnd.android.package-archive", installIntent.type)
        assertEquals("content", installIntent.data?.scheme)
        assertTrue(
            "Expected FileProvider authority in URI ${installIntent.data}",
            installIntent.data?.authority == "${app.packageName}.fileprovider",
        )
        assertTrue((installIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertTrue("APK must stay permanently on disk", apkFile.exists())
    }

    @Test
    @Config(sdk = [28])
    fun `pre-Q storage creates ReleaseFetch folder inside public Downloads directory permanently`() {
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val destination = PlatformDownloadStorage.openDestination(app, "LocalSend-1.15.0.apk")
        destination.outputStream.write(byteArrayOf(1, 2, 3, 4, 5))
        destination.commit()

        val uri = Uri.parse(destination.uriString)
        assertEquals("file", uri.scheme)
        val savedFile = File(uri.path!!)
        createdFiles += savedFile

        assertTrue(savedFile.exists())
        assertEquals("ReleaseFetch", savedFile.parentFile?.name)
        assertEquals(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath,
            savedFile.parentFile?.parentFile?.absolutePath,
        )
    }

    @Test
    fun `completed apk shows Install button instead of Open and auto-resumes after granting settings permission`() {
        val releaseFetchDir = releaseFetchPublicDir()
        val apkFile = File(releaseFetchDir, "localsend-arm64.apk").apply {
            writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 9, 8, 7))
        }
        createdFiles += apkFile

        val apkAsset = RawReleaseAsset(
            id = 101L,
            name = "localsend-arm64.apk",
            downloadUrl = "https://github.com/localsend/localsend/releases/download/v1.0/localsend-arm64.apk",
            sizeBytes = apkFile.length(),
            downloadCount = 500,
            contentType = "application/vnd.android.package-archive",
        )
        val desktopAsset = RawReleaseAsset(
            id = 102L,
            name = "localsend-win64.exe",
            downloadUrl = "https://github.com/localsend/localsend/releases/download/v1.0/localsend-win64.exe",
            sizeBytes = 25_000_000L,
            downloadCount = 200,
            contentType = "application/octet-stream",
        )

        val fakeDataSource = singleReleaseDataSource(
            repoFullName = "localsend/localsend",
            tagName = "v1.15.0",
            assets = listOf(apkAsset, desktopAsset),
        )

        var canInstallPermission = false
        val downloadsFlow = MutableStateFlow(
            mapOf(
                101L to DownloadItemState(
                    downloadId = 1L,
                    assetId = 101L,
                    fileName = "localsend-arm64.apk",
                    repoFullName = "localsend/localsend",
                    totalBytes = apkFile.length(),
                    downloadedBytes = apkFile.length(),
                    status = DownloadStatus.SUCCESSFUL,
                    progressPercent = 100,
                    localUri = apkFile.toURI().toString(),
                ),
                102L to DownloadItemState(
                    downloadId = 2L,
                    assetId = 102L,
                    fileName = "localsend-win64.exe",
                    repoFullName = "localsend/localsend",
                    totalBytes = 25_000_000L,
                    downloadedBytes = 25_000_000L,
                    status = DownloadStatus.SUCCESSFUL,
                    progressPercent = 100,
                    localUri = "content://downloads/public_downloads/2",
                ),
            ),
        )

        val fakeDownloader = object : DownloadController {
            override val downloadsByAssetId: StateFlow<Map<Long, DownloadItemState>> = downloadsFlow
            override fun startDownload(asset: ClassifiedAsset, repoFullName: String) = Result.success(1L)
            override fun openSystemDownloads() = true
            override fun dismissDownloadRecord(assetId: Long) {}
            override fun canRequestPackageInstalls(): Boolean = canInstallPermission
            override fun prepareApkInstall(assetId: Long, activityContext: Context?): ApkInstallPreparation {
                val item = downloadsFlow.value[assetId]!!
                return ApkInstallHelper.prepareInstall(
                    context = activityContext ?: app,
                    item = item,
                    canInstallOverride = canInstallPermission,
                )
            }
        }

        val viewModel = ReleaseAnalyzerViewModel(
            releaseRepository = fakeDataSource,
            historyRepository = historyRepository,
            downloadController = fakeDownloader,
            deviceProfile = testDevice,
        )

        composeTestRule.setContent {
            ReleaseFetchTheme(dynamicColor = false) {
                ReleaseFetchScreen(viewModel = viewModel)
            }
        }

        composeTestRule.onNodeWithTag("repo_url_input").performTextInput("localsend/localsend")
        composeTestRule.onNodeWithTag("analyze_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            composeTestRule.onAllNodes(hasTestTag("release_header_card")).fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("main_release_list")
            .performScrollToNode(hasTestTag("recommended_asset_card"))
        composeTestRule.onNodeWithTag("install_apk_101").assertIsDisplayed()
        composeTestRule.onNodeWithText("Install").assertIsDisplayed()

        composeTestRule.onNodeWithTag("main_release_list")
            .performScrollToNode(hasTestTag("open_download_102"))
        composeTestRule.onNodeWithTag("open_download_102").assertIsDisplayed()

        composeTestRule.onNodeWithTag("main_release_list")
            .performScrollToNode(hasTestTag("recommended_asset_card"))
        composeTestRule.onNodeWithTag("install_apk_101").performClick()
        composeTestRule.waitForIdle()

        val shadowActivity = Shadows.shadowOf(composeTestRule.activity)
        val startedSettingsForResult = shadowActivity.nextStartedActivityForResult
        assertNotNull(startedSettingsForResult)
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, startedSettingsForResult.intent.action)

        canInstallPermission = true
        shadowActivity.receiveResult(
            startedSettingsForResult.intent,
            Activity.RESULT_OK,
            Intent(),
        )
        composeTestRule.waitForIdle()

        val autoLaunchedInstaller = shadowActivity.nextStartedActivity
        assertNotNull(autoLaunchedInstaller)
        assertEquals(Intent.ACTION_VIEW, autoLaunchedInstaller.action)
        assertEquals("application/vnd.android.package-archive", autoLaunchedInstaller.type)
        assertTrue(apkFile.exists())
    }

    @Test
    fun `after clearing all app data, direct Downloads ReleaseFetch scan detects LocalSend APK and shows Install`() {
        // Scenario: User previously downloaded LocalSend's APK into Downloads/ReleaseFetch/
        val releaseFetchDir = releaseFetchPublicDir()
        val localSendBytes = ByteArray(1536) { index -> (index % 127).toByte() }
        val localSendApk = File(releaseFetchDir, "LocalSend-1.15.0-android-arm64.apk").apply {
            writeBytes(localSendBytes)
        }
        createdFiles += localSendApk

        // Simulate "Clear All App Data": Room DB is empty, SharedPreferences wiped, in-memory store wiped
        app.getSharedPreferences("releasefetch_update_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        DownloadStateStore.clearAll()
        assertTrue(kotlinx.coroutines.runBlocking { database.downloadedApkDao().getAll().isEmpty() })

        val localSendAsset = RawReleaseAsset(
            id = 501L,
            name = "LocalSend-1.15.0-android-arm64.apk",
            downloadUrl = "https://github.com/localsend/localsend/releases/download/v1.15.0/LocalSend-1.15.0-android-arm64.apk",
            sizeBytes = localSendBytes.size.toLong(),
            downloadCount = 12_000,
            contentType = "application/vnd.android.package-archive",
        )

        val realManager = ReleaseDownloadManager(context = app)
        val viewModel = ReleaseAnalyzerViewModel(
            releaseRepository = singleReleaseDataSource(
                repoFullName = "localsend/localsend",
                tagName = "v1.15.0",
                assets = listOf(localSendAsset),
            ),
            historyRepository = historyRepository,
            downloadController = realManager,
            deviceProfile = testDevice,
        )

        composeTestRule.setContent {
            ReleaseFetchTheme(dynamicColor = false) {
                ReleaseFetchScreen(viewModel = viewModel)
            }
        }

        composeTestRule.onNodeWithTag("repo_url_input").performTextInput("localsend/localsend")
        composeTestRule.onNodeWithTag("analyze_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            composeTestRule.onAllNodes(hasTestTag("release_header_card")).fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("main_release_list")
            .performScrollToNode(hasTestTag("recommended_asset_card"))
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            composeTestRule.onAllNodes(hasTestTag("install_apk_501")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("install_apk_501").assertIsDisplayed()
        composeTestRule.onNodeWithText("Install").assertIsDisplayed()

        // Manually delete APK from Downloads/ReleaseFetch -> refresh reverts Install back to Download
        assertTrue(localSendApk.delete())
        viewModel.refreshDownloadedApkStates()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            composeTestRule.onAllNodes(hasTestTag("download_recommended_button")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("main_release_list")
            .performScrollToNode(hasTestTag("download_recommended_button"))
        composeTestRule.onNodeWithTag("download_recommended_button").assertIsDisplayed()
    }

    @Test
    fun `direct folder detection distinguishes same generic filename across releases by size and MediaStore metadata`() = kotlinx.coroutines.test.runTest {
        val releaseFetchDir = releaseFetchPublicDir()
        val v1Bytes = ByteArray(1024) { 0x11 }
        val downloadedApkFile = File(releaseFetchDir, "app-release.apk").apply {
            writeBytes(v1Bytes)
        }
        createdFiles += downloadedApkFile

        // Clear all in-memory & DB history
        DownloadStateStore.clearAll()
        assertTrue(database.downloadedApkDao().getAll().isEmpty())

        val v1Asset = RawReleaseAsset(
            id = 1001L,
            name = "app-release.apk",
            downloadUrl = "https://github.com/acme/app/releases/download/v1.0/app-release.apk",
            sizeBytes = 1024L,
            downloadCount = 100,
            contentType = "application/vnd.android.package-archive",
        )
        // v2.0 uses the exact same filename "app-release.apk" but has a different asset size (2048L)
        val v2Asset = RawReleaseAsset(
            id = 2002L,
            name = "app-release.apk",
            downloadUrl = "https://github.com/acme/app/releases/download/v2.0/app-release.apk",
            sizeBytes = 2048L,
            downloadCount = 50,
            contentType = "application/vnd.android.package-archive",
        )

        val v2Release = RawRelease(
            id = 20L,
            tagName = "v2.0",
            name = "v2.0",
            publishedAt = "2026-11-10T10:00:00Z",
            isPrerelease = false,
            body = "Release 2.0",
            assets = listOf(v2Asset),
        )
        val v1Release = RawRelease(
            id = 10L,
            tagName = "v1.0",
            name = "v1.0",
            publishedAt = "2026-11-01T10:00:00Z",
            isPrerelease = false,
            body = "Release 1.0",
            assets = listOf(v1Asset),
        )

        val fakeDataSource = object : ReleaseAnalyzerDataSource {
            override suspend fun analyzeRepository(
                identifier: RepoIdentifier,
                deviceProfile: DeviceProfile,
            ): ReleaseFetchOutcome {
                val classifiedV2 = AssetClassifier.classifySingleRelease(
                    raw = v2Release,
                    isLatest = true,
                    deviceProfile = deviceProfile,
                )
                return ReleaseFetchOutcome.Success(
                    com.tombytee.releasefetch.domain.AnalyzedRepository(
                        identifier = identifier,
                        canonicalFullName = "acme/app",
                        ownerAvatarUrl = null,
                        rawReleases = listOf(v2Release, v1Release),
                        classifiedCache = mapOf(v2Release.id to classifiedV2),
                        latestReleaseIndex = 0,
                        currentPage = 1,
                        hasMoreReleases = false,
                    ),
                )
            }
        }

        val realManager = ReleaseDownloadManager(context = app)
        val viewModel = ReleaseAnalyzerViewModel(
            releaseRepository = fakeDataSource,
            historyRepository = historyRepository,
            downloadController = realManager,
            deviceProfile = testDevice,
        )

        composeTestRule.setContent {
            ReleaseFetchTheme(dynamicColor = false) {
                ReleaseFetchScreen(viewModel = viewModel)
            }
        }

        composeTestRule.onNodeWithTag("repo_url_input").performTextInput("acme/app")
        composeTestRule.onNodeWithTag("analyze_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            composeTestRule.onAllNodes(hasTestTag("release_header_card")).fetchSemanticsNodes().isNotEmpty()
        }

        // Latest release is v2.0 (same filename "app-release.apk", different size 2048 != 1024) -> MUST show Download
        composeTestRule.onNodeWithTag("main_release_list")
            .performScrollToNode(hasTestTag("recommended_asset_card"))
        composeTestRule.onNodeWithTag("download_recommended_button").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodes(hasTestTag("install_apk_2002")).fetchSemanticsNodes().isEmpty())

        // Switch to v1.0 -> matches app-release.apk (1024 bytes) in Downloads/ReleaseFetch/ -> shows Install
        composeTestRule.onNodeWithTag("main_release_list")
            .performScrollToNode(hasTestTag("version_switcher_button"))
        composeTestRule.onNodeWithTag("version_switcher_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodes(hasTestTag("version_option_v1.0")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("version_option_v1.0").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            composeTestRule.onAllNodes(hasTestTag("install_apk_1001")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("main_release_list")
            .performScrollToNode(hasTestTag("recommended_asset_card"))
        composeTestRule.onNodeWithTag("install_apk_1001").assertIsDisplayed()
    }

    @Test
    fun `MediaStore Downloads query filters by RELATIVE_PATH and DOWNLOAD_URI without Room or SharedPreferences`() {
        val releaseFetchDir = releaseFetchPublicDir()
        val matchingFile = File(releaseFetchDir, "LocalSend-1.15.0.apk").apply {
            writeBytes(ByteArray(2048) { 0x22 })
        }
        createdFiles += matchingFile

        val otherDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "OtherApp",
        ).apply { mkdirs() }
        val wrongFolderFile = File(otherDir, "LocalSend-1.15.0.apk").apply {
            writeBytes(ByteArray(2048) { 0x33 })
        }
        createdFiles += wrongFolderFile

        // Register fake MediaStore ContentProvider simulating Android MediaStore.Downloads rows
        val fakeProvider = object : ContentProvider() {
            override fun onCreate() = true
            override fun getType(uri: Uri) = "application/vnd.android.package-archive"
            override fun insert(uri: Uri, values: ContentValues?) = null
            override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
            override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

            override fun query(
                uri: Uri,
                projection: Array<out String>?,
                selection: String?,
                selectionArgs: Array<out String>?,
                sortOrder: String?,
            ): Cursor {
                val cols = arrayOf(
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
                return MatrixCursor(cols).apply {
                    // Row 1: Pending file (must be ignored)
                    addRow(
                        arrayOf<Any?>(
                            10L,
                            "LocalSend-1.15.0.apk",
                            2048L,
                            "${Environment.DIRECTORY_DOWNLOADS}/ReleaseFetch/",
                            matchingFile.absolutePath,
                            1,
                            1_700_000_000L,
                            "https://github.com/localsend/localsend/releases/download/v1.15.0/LocalSend-1.15.0.apk",
                            "https://github.com/localsend/localsend/releases/tag/v1.15.0",
                        ),
                    )
                    // Row 2: Wrong folder Download/OtherApp/ (must be ignored)
                    addRow(
                        arrayOf<Any?>(
                            11L,
                            "LocalSend-1.15.0.apk",
                            2048L,
                            "${Environment.DIRECTORY_DOWNLOADS}/OtherApp/",
                            wrongFolderFile.absolutePath,
                            0,
                            1_700_000_010L,
                            "https://github.com/localsend/localsend/releases/download/v1.15.0/LocalSend-1.15.0.apk",
                            "https://github.com/localsend/localsend/releases/tag/v1.15.0",
                        ),
                    )
                    // Row 3: Valid Download/ReleaseFetch/ APK
                    addRow(
                        arrayOf<Any?>(
                            12L,
                            "LocalSend-1.15.0.apk",
                            2048L,
                            "${Environment.DIRECTORY_DOWNLOADS}/ReleaseFetch/",
                            matchingFile.absolutePath,
                            0,
                            1_700_000_020L,
                            "https://github.com/localsend/localsend/releases/download/v1.15.0/LocalSend-1.15.0.apk",
                            "https://github.com/localsend/localsend/releases/tag/v1.15.0",
                        ),
                    )
                }
            }
        }
        Shadows.shadowOf(app.contentResolver).let {
            org.robolectric.shadows.ShadowContentResolver.registerProviderInternal(
                MediaStore.AUTHORITY,
                fakeProvider,
            )
        }

        val scanResult = PlatformReleaseFetchApkScanner.scanReleaseFetchFolder(app)
        assertEquals(FolderAccessState.Granted, scanResult.accessState)
        assertEquals(1, scanResult.apks.size)
        val scanned = scanResult.apks.single()
        assertEquals("LocalSend-1.15.0.apk", scanned.displayName)
        assertEquals(2048L, scanned.sizeBytes)
        assertEquals(
            "https://github.com/localsend/localsend/releases/download/v1.15.0/LocalSend-1.15.0.apk",
            scanned.mediaDownloadUrl,
        )
        assertEquals(ScanSource.MEDIA_STORE, scanned.source)
    }

    @Test
    @Config(sdk = [28])
    fun `pre-Q missing storage permission surfaces folder access prompt instead of silently ignoring existing APKs`() {
        val releaseFetchDir = releaseFetchPublicDir()
        val apkBytes = ByteArray(1200) { 0x44 }
        val apkFile = File(releaseFetchDir, "LocalSend-1.15.0-arm64.apk").apply {
            writeBytes(apkBytes)
        }
        createdFiles += apkFile

        // Simulate Clear All App Data on Android 9 (runtime storage permission revoked)
        Shadows.shadowOf(app).denyPermissions(
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
            Manifest.permission.READ_EXTERNAL_STORAGE,
        )

        val apkAsset = RawReleaseAsset(
            id = 601L,
            name = "LocalSend-1.15.0-arm64.apk",
            downloadUrl = "https://github.com/localsend/localsend/releases/download/v1.15.0/LocalSend-1.15.0-arm64.apk",
            sizeBytes = apkBytes.size.toLong(),
            downloadCount = 1000,
            contentType = "application/vnd.android.package-archive",
        )

        val realManager = ReleaseDownloadManager(context = app)
        val viewModel = ReleaseAnalyzerViewModel(
            releaseRepository = singleReleaseDataSource("localsend/localsend", "v1.15.0", listOf(apkAsset)),
            historyRepository = historyRepository,
            downloadController = realManager,
            deviceProfile = testDevice,
        )

        composeTestRule.setContent {
            ReleaseFetchTheme(dynamicColor = false) {
                ReleaseFetchScreen(viewModel = viewModel)
            }
        }

        composeTestRule.onNodeWithTag("repo_url_input").performTextInput("localsend/localsend")
        composeTestRule.onNodeWithTag("analyze_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            composeTestRule.onAllNodes(hasTestTag("release_header_card")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("main_release_list")
            .performScrollToNode(hasTestTag("folder_access_prompt_card"))
        composeTestRule.onNodeWithTag("grant_folder_access_button").assertIsDisplayed()
        assertEquals(
            FolderAccessState.PermissionRequired(FolderPermissionKind.LEGACY_STORAGE),
            viewModel.folderAccessState.value,
        )

        // Grant permission & refresh -> APK is immediately detected and Install button appears
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        viewModel.refreshDownloadedApkStates()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            viewModel.folderAccessState.value == FolderAccessState.Granted
        }
        composeTestRule.onNodeWithTag("main_release_list")
            .performScrollToNode(hasTestTag("recommended_asset_card"))
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            composeTestRule.onAllNodes(hasTestTag("install_apk_601")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("install_apk_601").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodes(hasTestTag("folder_access_prompt_card")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    @Config(sdk = [35])
    fun `scoped storage without SAF or visible MediaStore APKs surfaces SAF folder prompt and recovers after SAF grant`() {
        var safGranted = false
        val safTreeUri = Uri.parse(
            "content://com.android.externalstorage.documents/tree/primary%3ADownload%2FReleaseFetch",
        )
        val safDocUri = DocumentsContract.buildDocumentUriUsingTree(
            safTreeUri,
            "primary:Download/ReleaseFetch/LocalSend-1.15.0-arm64.apk",
        )

        val scopedScanner = object : ReleaseFetchApkScanner {
            override fun takePersistableFolderPermission(context: Context, treeUri: Uri): Boolean {
                safGranted = treeUri == safTreeUri
                return safGranted
            }

            override fun scanReleaseFetchFolder(context: Context): FolderScanResult {
                return if (!safGranted) {
                    // Simulates Android 15 Scoped Storage hiding pre-Clear-Data non-owned APK in MediaStore
                    FolderScanResult(
                        apks = emptyList(),
                        accessState = FolderAccessState.PermissionRequired(FolderPermissionKind.SCOPED_SAF_FOLDER),
                    )
                } else {
                    FolderScanResult(
                        apks = listOf(
                            ScannedApkFile(
                                uriString = safDocUri.toString(),
                                displayName = "LocalSend-1.15.0-arm64.apk",
                                sizeBytes = 4096L,
                                lastModifiedMs = 1_700_000_000_000L,
                                source = ScanSource.SAF_TREE,
                            ),
                        ),
                        accessState = FolderAccessState.Granted,
                    )
                }
            }
        }

        val apkAsset = RawReleaseAsset(
            id = 701L,
            name = "LocalSend-1.15.0-arm64.apk",
            downloadUrl = "https://github.com/localsend/localsend/releases/download/v1.15.0/LocalSend-1.15.0-arm64.apk",
            sizeBytes = 4096L,
            downloadCount = 900,
            contentType = "application/vnd.android.package-archive",
        )

        val manager = ReleaseDownloadManager(
            context = app,
            apkScanner = scopedScanner,
        )
        val viewModel = ReleaseAnalyzerViewModel(
            releaseRepository = singleReleaseDataSource("localsend/localsend", "v1.15.0", listOf(apkAsset)),
            historyRepository = historyRepository,
            downloadController = manager,
            deviceProfile = testDevice,
        )

        composeTestRule.setContent {
            ReleaseFetchTheme(dynamicColor = false) {
                ReleaseFetchScreen(viewModel = viewModel)
            }
        }

        composeTestRule.onNodeWithTag("repo_url_input").performTextInput("localsend/localsend")
        composeTestRule.onNodeWithTag("analyze_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            composeTestRule.onAllNodes(hasTestTag("release_header_card")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("main_release_list")
            .performScrollToNode(hasTestTag("folder_access_prompt_card"))
        composeTestRule.onNodeWithTag("grant_folder_access_button").assertIsDisplayed()
        assertEquals(
            FolderAccessState.PermissionRequired(FolderPermissionKind.SCOPED_SAF_FOLDER),
            viewModel.folderAccessState.value,
        )

        // User grants SAF access to Downloads/ReleaseFetch -> APK detected immediately -> Install appears
        viewModel.onSafFolderPicked(safTreeUri)

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            viewModel.folderAccessState.value == FolderAccessState.Granted
        }
        composeTestRule.onNodeWithTag("main_release_list")
            .performScrollToNode(hasTestTag("recommended_asset_card"))
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            composeTestRule.onAllNodes(hasTestTag("install_apk_701")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("install_apk_701").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodes(hasTestTag("folder_access_prompt_card")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `viewmodel integrates checkApkExists on every release list refresh and UI updates Install vs Download state`() {
        var apkPresentOnStorage = true
        val checkCalls = mutableListOf<Long>()

        val arm64Asset = RawReleaseAsset(
            id = 801L,
            name = "demo-arm64.apk",
            downloadUrl = "https://github.com/acme/demo/releases/download/v2.0/demo-arm64.apk",
            sizeBytes = 2048L,
            downloadCount = 400,
            contentType = "application/vnd.android.package-archive",
        )
        val x86Asset = RawReleaseAsset(
            id = 802L,
            name = "demo-x86_64.apk",
            downloadUrl = "https://github.com/acme/demo/releases/download/v2.0/demo-x86_64.apk",
            sizeBytes = 2048L,
            downloadCount = 100,
            contentType = "application/vnd.android.package-archive",
        )
        val releaseV2 = RawRelease(
            id = 200L,
            tagName = "v2.0",
            name = "v2.0",
            publishedAt = "2026-11-10T10:00:00Z",
            isPrerelease = false,
            body = "Release 2.0",
            assets = listOf(arm64Asset, x86Asset),
        )
        val olderReleaseV1 = RawRelease(
            id = 100L,
            tagName = "v1.0",
            name = "v1.0",
            publishedAt = "2026-10-10T10:00:00Z",
            isPrerelease = false,
            body = "Release 1.0",
            assets = listOf(arm64Asset),
        )

        val pagedDataSource = object : ReleaseAnalyzerDataSource {
            override suspend fun analyzeRepository(
                identifier: RepoIdentifier,
                deviceProfile: DeviceProfile,
            ): ReleaseFetchOutcome {
                val classified = AssetClassifier.classifySingleRelease(
                    raw = releaseV2,
                    isLatest = true,
                    deviceProfile = deviceProfile,
                )
                return ReleaseFetchOutcome.Success(
                    com.tombytee.releasefetch.domain.AnalyzedRepository(
                        identifier = identifier,
                        canonicalFullName = "acme/demo",
                        ownerAvatarUrl = null,
                        rawReleases = listOf(releaseV2),
                        classifiedCache = mapOf(releaseV2.id to classified),
                        latestReleaseIndex = 0,
                        currentPage = 1,
                        hasMoreReleases = true,
                    ),
                )
            }

            override suspend fun fetchReleasesPage(
                identifier: RepoIdentifier,
                page: Int,
            ): Result<ReleasesPageResult> {
                return Result.success(
                    ReleasesPageResult(
                        releases = listOf(olderReleaseV1),
                        hasMoreReleases = false,
                    ),
                )
            }
        }

        val storageCheckDownloader = object : DownloadController {
            override val downloadsByAssetId: StateFlow<Map<Long, DownloadItemState>> =
                MutableStateFlow(emptyMap())

            override fun startDownload(asset: ClassifiedAsset, repoFullName: String) = Result.success(1L)
            override fun openSystemDownloads() = true
            override fun dismissDownloadRecord(assetId: Long) {}

            override suspend fun checkApkExists(
                repoFullName: String,
                release: ClassifiedRelease,
                asset: ClassifiedAsset,
            ): Boolean {
                checkCalls += asset.id
                return apkPresentOnStorage && asset.id == 801L
            }
        }

        val viewModel = ReleaseAnalyzerViewModel(
            releaseRepository = pagedDataSource,
            historyRepository = historyRepository,
            downloadController = storageCheckDownloader,
            deviceProfile = testDevice,
        )

        composeTestRule.setContent {
            ReleaseFetchTheme(dynamicColor = false) {
                ReleaseFetchScreen(viewModel = viewModel)
            }
        }

        // Initial repository load triggers checkApkExists and shows Install for 801, Download for 802
        composeTestRule.onNodeWithTag("repo_url_input").performTextInput("acme/demo")
        composeTestRule.onNodeWithTag("analyze_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            composeTestRule.onAllNodes(hasTestTag("release_header_card")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("main_release_list")
            .performScrollToNode(hasTestTag("recommended_asset_card"))

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            composeTestRule.onAllNodes(hasTestTag("install_apk_801")).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(mapOf(801L to true, 802L to false), viewModel.apkExistsByAssetId.value)
        assertTrue(801L in checkCalls && 802L in checkCalls)

        // Simulate APK removal on storage before refreshing release list via loadMoreReleases()
        apkPresentOnStorage = false
        checkCalls.clear()
        viewModel.loadMoreReleases()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            composeTestRule.onAllNodes(hasTestTag("download_recommended_button")).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(mapOf(801L to false, 802L to false), viewModel.apkExistsByAssetId.value)
        assertTrue(801L in checkCalls && 802L in checkCalls)
        composeTestRule.onNodeWithTag("download_recommended_button").assertIsDisplayed()

        // Simulate APK restored on storage, then re-analyze repository -> Install button reappears
        apkPresentOnStorage = true
        checkCalls.clear()
        viewModel.analyzeRepository("acme/demo")

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            composeTestRule.onAllNodes(hasTestTag("release_header_card")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("main_release_list")
            .performScrollToNode(hasTestTag("recommended_asset_card"))

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.shadowMainLooper().idleFor(25L, TimeUnit.MILLISECONDS)
            composeTestRule.onAllNodes(hasTestTag("install_apk_801")).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(mapOf(801L to true, 802L to false), viewModel.apkExistsByAssetId.value)
        assertTrue(801L in checkCalls && 802L in checkCalls)
    }

    private fun singleReleaseDataSource(
        repoFullName: String,
        tagName: String,
        assets: List<RawReleaseAsset>,
    ): ReleaseAnalyzerDataSource {
        return object : ReleaseAnalyzerDataSource {
            override suspend fun analyzeRepository(
                identifier: RepoIdentifier,
                deviceProfile: DeviceProfile,
            ): ReleaseFetchOutcome {
                val raw = RawRelease(
                    id = 1L,
                    tagName = tagName,
                    name = tagName,
                    publishedAt = "2026-11-01T10:00:00Z",
                    isPrerelease = false,
                    body = "Release notes",
                    assets = assets,
                )
                val classified = AssetClassifier.classifySingleRelease(
                    raw = raw,
                    isLatest = true,
                    deviceProfile = deviceProfile,
                )
                return ReleaseFetchOutcome.Success(
                    com.tombytee.releasefetch.domain.AnalyzedRepository(
                        identifier = identifier,
                        canonicalFullName = repoFullName,
                        ownerAvatarUrl = null,
                        rawReleases = listOf(raw),
                        classifiedCache = mapOf(raw.id to classified),
                        latestReleaseIndex = 0,
                        currentPage = 1,
                        hasMoreReleases = false,
                    ),
                )
            }
        }
    }
}
