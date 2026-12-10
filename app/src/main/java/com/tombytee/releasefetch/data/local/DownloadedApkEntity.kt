package com.tombytee.releasefetch.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "downloaded_apks")
data class DownloadedApkEntity(
    @PrimaryKey val assetId: Long,
    val repoFullName: String,
    val releaseId: Long,
    val releaseTag: String,
    val assetName: String,
    val downloadUrl: String,
    val localUri: String,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val downloadedAtMs: Long,
)
