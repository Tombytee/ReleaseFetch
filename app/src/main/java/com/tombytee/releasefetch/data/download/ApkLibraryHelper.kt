package com.tombytee.releasefetch.data.download

import java.util.Locale

enum class ApkSortOrder(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    NAME("Name"),
    SIZE("File size"),
}

data class ApkStorageSummary(
    val totalCount: Int,
    val totalBytes: Long,
)

object ApkLibraryHelper {
    fun summarizeStorage(apks: List<ScannedApkFile>): ApkStorageSummary {
        var total = 0L
        for (apk in apks) {
            if (apk.sizeBytes > 0L) {
                total += apk.sizeBytes
            }
        }
        return ApkStorageSummary(totalCount = apks.size, totalBytes = total)
    }

    fun filterAndSort(
        apks: List<ScannedApkFile>,
        query: String,
        sortOrder: ApkSortOrder,
    ): List<ScannedApkFile> {
        val trimmed = query.trim()
        val filtered = if (trimmed.isEmpty()) {
            apks
        } else {
            val lowerQuery = trimmed.lowercase(Locale.ROOT)
            apks.filter { it.displayName.lowercase(Locale.ROOT).contains(lowerQuery) }
        }
        return when (sortOrder) {
            ApkSortOrder.NEWEST -> filtered.sortedWith(
                compareByDescending<ScannedApkFile> { it.lastModifiedMs }
                    .thenBy { it.displayName.lowercase(Locale.ROOT) },
            )
            ApkSortOrder.OLDEST -> filtered.sortedWith(
                compareBy<ScannedApkFile> { it.lastModifiedMs }
                    .thenBy { it.displayName.lowercase(Locale.ROOT) },
            )
            ApkSortOrder.NAME -> filtered.sortedWith(
                compareBy<ScannedApkFile> { it.displayName.lowercase(Locale.ROOT) }
                    .thenByDescending { it.lastModifiedMs },
            )
            ApkSortOrder.SIZE -> filtered.sortedWith(
                compareByDescending<ScannedApkFile> { it.sizeBytes }
                    .thenBy { it.displayName.lowercase(Locale.ROOT) },
            )
        }
    }
}
