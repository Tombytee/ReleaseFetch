package com.tombytee.releasefetch.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface DownloadedApkDao {
    @Query("SELECT * FROM downloaded_apks")
    suspend fun getAll(): List<DownloadedApkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadedApkEntity)

    @Query("DELETE FROM downloaded_apks WHERE assetId = :assetId")
    suspend fun deleteByAssetId(assetId: Long)

    @Query("DELETE FROM downloaded_apks WHERE assetId IN (:assetIds)")
    suspend fun deleteByAssetIds(assetIds: List<Long>)
}
