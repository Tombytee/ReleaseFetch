package com.tombytee.releasefetch

import com.squareup.moshi.Moshi
import com.tombytee.releasefetch.data.local.RepoCacheSerializer
import com.tombytee.releasefetch.data.remote.GitHubReleaseDto
import com.tombytee.releasefetch.data.remote.GitHubRepoDto
import com.tombytee.releasefetch.data.update.ManifestValidationResult
import com.tombytee.releasefetch.data.update.UpdateManifestValidator
import com.tombytee.releasefetch.domain.RawRelease
import com.tombytee.releasefetch.domain.RawReleaseAsset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies all JSON DTOs serialize/deserialize using KSP-generated Moshi adapters alone
 * (without moshi-kotlin / kotlin-reflect on the runtime classpath).
 */
class MoshiCodegenSerializationTest {

    @Test
    fun `GitHub DTOs decode with default values via KSP adapters`() {
        val moshi = Moshi.Builder().build()
        val repoAdapter = moshi.adapter(GitHubRepoDto::class.java)
        val releaseAdapter = moshi.adapter(GitHubReleaseDto::class.java)

        val repo = repoAdapter.fromJson(
            """{"id":10,"name":"ReleaseFetch","full_name":"Tombytee/ReleaseFetch","owner":{"login":"Tombytee"}}""",
        )
        assertNotNull(repo)
        assertEquals("Tombytee/ReleaseFetch", repo!!.fullName)
        assertEquals(null, repo.owner.avatarUrl)

        val release = releaseAdapter.fromJson(
            """{"id":99,"tag_name":"v1.6","assets":[{"id":1,"name":"app.apk","browser_download_url":"https://github.com/a/b/app.apk","size":12345}]}""",
        )
        assertNotNull(release)
        assertEquals("v1.6", release!!.tagName)
        assertFalse(release.draft)
        assertFalse(release.prerelease)
        assertEquals(1, release.assets.size)
        assertEquals(0, release.assets.first().downloadCount)
    }

    @Test
    fun `RepoCacheSerializer and UpdateManifestValidator round-trip without kotlin-reflect`() {
        val raw = listOf(
            RawRelease(
                id = 42L,
                tagName = "v1.6",
                name = "Release 1.6",
                publishedAt = "2026-12-05T00:00:00Z",
                isPrerelease = false,
                body = "Notes",
                assets = listOf(
                    RawReleaseAsset(
                        id = 7L,
                        name = "ReleaseFetch-arm64.apk",
                        downloadUrl = "https://github.com/Tombytee/ReleaseFetch/releases/download/v1.6/app.apk",
                        sizeBytes = 4_200_000L,
                        downloadCount = 15,
                        contentType = "application/vnd.android.package-archive",
                    ),
                ),
            ),
        )
        val encoded = RepoCacheSerializer.encode(raw)
        val decoded = RepoCacheSerializer.decode(encoded)
        assertEquals(raw, decoded)

        val updateResult = UpdateManifestValidator.parseAndValidate(
            """{"versionName":"1.7","versionCode":7,"apkUrl":"https://github.com/Tombytee/ReleaseFetch-Update/releases/download/v1.7/app.apk"}""",
        )
        assertTrue(updateResult is ManifestValidationResult.Valid)
        val valid = updateResult as ManifestValidationResult.Valid
        assertEquals("1.7", valid.manifest.versionName)
        assertFalse(valid.manifest.mandatoryUpdate)
    }
}
