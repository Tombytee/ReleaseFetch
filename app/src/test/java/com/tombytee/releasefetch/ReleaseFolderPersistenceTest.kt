package com.tombytee.releasefetch

import android.content.Context
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import com.tombytee.releasefetch.data.download.AppUpdateReceiver
import com.tombytee.releasefetch.data.download.ReleaseFolderManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReleaseFolderPersistenceTest {

    @Test
    fun `ReleaseFolderManager ensures Downloads ReleaseFetch folder exists on startup and recreation after deletion`() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)

        val folder = ReleaseFolderManager.ensureReleaseFetchFolderExists(app)
        assertIdentityAndExists(folder)

        // Simulate manual deletion of folder
        assertTrue(folder!!.delete() || !folder.exists())

        // Re-verification recreates folder automatically
        val recreated = ReleaseFolderManager.ensureReleaseFetchFolderExists(app)
        assertIdentityAndExists(recreated)
    }

    @Test
    fun `AppUpdateReceiver triggers folder recreation on ACTION_MY_PACKAGE_REPLACED`() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)

        val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val releaseFetchDir = File(publicDownloads, ReleaseFolderManager.RELEASE_FETCH_FOLDER)
        if (releaseFetchDir.exists()) {
            releaseFetchDir.delete()
        }
        assertTrue(!releaseFetchDir.exists())

        val receiver = AppUpdateReceiver()
        val intent = android.content.Intent(android.content.Intent.ACTION_MY_PACKAGE_REPLACED)
        receiver.onReceive(app, intent)

        assertTrue(releaseFetchDir.exists())
        assertTrue(releaseFetchDir.isDirectory)
    }

    private fun assertIdentityAndExists(folder: File?) {
        assertTrue(folder != null)
        assertTrue(folder!!.exists())
        assertTrue(folder.isDirectory)
        assertEquals(ReleaseFolderManager.RELEASE_FETCH_FOLDER, folder.name)
    }
}
