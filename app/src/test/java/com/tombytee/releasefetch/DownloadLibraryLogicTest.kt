package com.tombytee.releasefetch

import com.tombytee.releasefetch.data.download.ApkLibraryHelper
import com.tombytee.releasefetch.data.download.ApkSortOrder
import com.tombytee.releasefetch.data.download.ScanSource
import com.tombytee.releasefetch.data.download.ScannedApkFile
import com.tombytee.releasefetch.domain.AssetClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadLibraryLogicTest {

    private val sampleApks = listOf(
        ScannedApkFile(
            uriString = "file:///storage/Downloads/ReleaseFetch/zeta-1.0.apk",
            displayName = "zeta-1.0.apk",
            sizeBytes = 12_000_000L,
            lastModifiedMs = 1_700_000_000_000L,
            source = ScanSource.DIRECT_FILE,
        ),
        ScannedApkFile(
            uriString = "file:///storage/Downloads/ReleaseFetch/alpha-2.1.apk",
            displayName = "alpha-2.1.apk",
            sizeBytes = 4_500_000L,
            lastModifiedMs = 1_720_000_000_000L,
            source = ScanSource.DIRECT_FILE,
        ),
        ScannedApkFile(
            uriString = "file:///storage/Downloads/ReleaseFetch/beta-arm64.apk",
            displayName = "beta-arm64.apk",
            sizeBytes = 25_000_000L,
            lastModifiedMs = 1_710_000_000_000L,
            source = ScanSource.DIRECT_FILE,
        ),
    )

    @Test
    fun `summarizeStorage aggregates APK count and total bytes`() {
        val summary = ApkLibraryHelper.summarizeStorage(sampleApks)
        assertEquals(3, summary.totalCount)
        assertEquals(41_500_000L, summary.totalBytes)

        val emptySummary = ApkLibraryHelper.summarizeStorage(emptyList())
        assertEquals(0, emptySummary.totalCount)
        assertEquals(0L, emptySummary.totalBytes)
    }

    @Test
    fun `filterAndSort filters by query and sorts across all modes`() {
        val newest = ApkLibraryHelper.filterAndSort(sampleApks, "", ApkSortOrder.NEWEST)
        assertEquals(listOf("alpha-2.1.apk", "beta-arm64.apk", "zeta-1.0.apk"), newest.map { it.displayName })

        val oldest = ApkLibraryHelper.filterAndSort(sampleApks, "", ApkSortOrder.OLDEST)
        assertEquals(listOf("zeta-1.0.apk", "beta-arm64.apk", "alpha-2.1.apk"), oldest.map { it.displayName })

        val byName = ApkLibraryHelper.filterAndSort(sampleApks, "", ApkSortOrder.NAME)
        assertEquals(listOf("alpha-2.1.apk", "beta-arm64.apk", "zeta-1.0.apk"), byName.map { it.displayName })

        val bySize = ApkLibraryHelper.filterAndSort(sampleApks, "", ApkSortOrder.SIZE)
        assertEquals(listOf("beta-arm64.apk", "zeta-1.0.apk", "alpha-2.1.apk"), bySize.map { it.displayName })

        val searched = ApkLibraryHelper.filterAndSort(sampleApks, "ARM64", ApkSortOrder.NAME)
        assertEquals(listOf("beta-arm64.apk"), searched.map { it.displayName })
    }

    @Test
    fun `formatTransferSpeed and formatModifiedDate produce clean labels`() {
        assertEquals("", AssetClassifier.formatTransferSpeed(0L))
        assertEquals("512 B/s", AssetClassifier.formatTransferSpeed(512L))
        assertEquals("1.5 MB/s", AssetClassifier.formatTransferSpeed(1_572_864L))
        assertEquals("Date unknown", AssetClassifier.formatModifiedDate(0L))
        assertTrue(AssetClassifier.formatModifiedDate(1_720_000_000_000L).isNotBlank())
    }
}
