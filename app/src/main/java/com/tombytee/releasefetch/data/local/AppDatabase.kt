package com.tombytee.releasefetch.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [SavedRepoEntity::class, CachedRepoPageEntity::class, DownloadedApkEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun savedRepoDao(): SavedRepoDao
    abstract fun repoCacheDao(): RepoCacheDao
    abstract fun downloadedApkDao(): DownloadedApkDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_repo_pages` (
                        `repoKey` TEXT NOT NULL,
                        `canonicalFullName` TEXT NOT NULL,
                        `ownerAvatarUrl` TEXT,
                        `etag` TEXT,
                        `releasesJson` TEXT NOT NULL,
                        `hasMoreReleases` INTEGER NOT NULL,
                        `cachedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`repoKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `downloaded_apks` (
                        `assetId` INTEGER NOT NULL,
                        `repoFullName` TEXT NOT NULL,
                        `releaseId` INTEGER NOT NULL,
                        `releaseTag` TEXT NOT NULL,
                        `assetName` TEXT NOT NULL,
                        `downloadUrl` TEXT NOT NULL,
                        `localUri` TEXT NOT NULL,
                        `totalBytes` INTEGER NOT NULL,
                        `downloadedBytes` INTEGER NOT NULL,
                        `downloadedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`assetId`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "releasefetch_db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
