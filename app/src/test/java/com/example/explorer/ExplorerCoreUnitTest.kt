package com.example.explorer

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.explorer.archives.ArchiveFormat
import com.example.explorer.archives.ArchiveRepository
import com.example.explorer.archives.CreateArchiveOptions
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.security.VaultCrypto
import com.example.explorer.settings.SettingsRepository
import com.example.model.ExplorerSortField
import com.example.model.ExplorerViewMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExplorerCoreUnitTest {

    @Test
    fun `categorizes files accurately across domains`() {
        assertEquals("WHATSAPP", ExplorerFormatters.categorizeFile("IMG_1.jpg", "image/jpeg", "Android/media/com.whatsapp/Media", false))
        assertEquals("TELEGRAM", ExplorerFormatters.categorizeFile("clip.mp4", "video/mp4", "Android/media/org.telegram.messenger/Telegram", false))
        assertEquals("SCREENSHOTS", ExplorerFormatters.categorizeFile("shot.png", "image/png", "Pictures/Screenshots", false))
        assertEquals("CAMERA", ExplorerFormatters.categorizeFile("DSC_1.jpg", "image/jpeg", "DCIM/Camera", false))
        assertEquals("APKS", ExplorerFormatters.categorizeFile("tool.apk", "application/vnd.android.package-archive", "Download", false))
        assertEquals("ARCHIVES", ExplorerFormatters.categorizeFile("pack.7z", "application/x-7z-compressed", "Docs", false))
        assertEquals("PDF", ExplorerFormatters.categorizeFile("report.pdf", "application/pdf", "Docs", false))
        assertEquals("TEXT", ExplorerFormatters.categorizeFile("notes.json", "application/json", "Code", false))
        assertEquals("MP4", ExplorerFormatters.badgeOf(false, "video.mp4"))
        assertTrue(ExplorerFormatters.isHiddenName(".nomedia"))
        assertFalse(ExplorerFormatters.isHiddenName("visible.txt"))
    }

    @Test
    fun `pin hash and verify round trip`() {
        val (hash, salt) = VaultCrypto.hashPin("4829")
        assertTrue(VaultCrypto.verifyPin("4829", hash, salt))
        assertFalse(VaultCrypto.verifyPin("0000", hash, salt))
        assertFalse(VaultCrypto.verifyPin("4829", "", salt))
    }

    @Test
    fun `zip create inspect and extract round trip`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = ArchiveRepository(context)
        val src = File(context.cacheDir, "unit_src.txt").apply { writeText("kryptic-explorer-test") }
        val archive = repo.createArchiveFromUris(
            sourceUris = listOf(Uri.fromFile(src) to "hello.txt"),
            options = CreateArchiveOptions(outputName = "unit_test", format = ArchiveFormat.ZIP, compressionLevel = 5)
        ).getOrThrow()

        val info = repo.inspectArchive(archive)
        assertEquals(ArchiveFormat.ZIP, info.format)
        assertEquals(1, info.entries.size)
        assertEquals("hello.txt", info.entries.first().path)

        val outDir = File(context.cacheDir, "unit_extract_${System.currentTimeMillis()}")
        val extracted = repo.extractArchive(archive, outDir).getOrThrow()
        assertEquals(1, extracted)
        assertEquals("kryptic-explorer-test", File(outDir, "hello.txt").readText())

        src.delete()
        archive.delete()
        outDir.deleteRecursively()
    }

    @Test
    fun `settings json backup and restore round trip`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(context)
        repo.setViewMode(ExplorerViewMode.GRID)
        repo.setSort(ExplorerSortField.SIZE, true)
        repo.setShowHidden(true)
        repo.setLowStorageThresholdGb(5)

        val json = repo.exportSettingsJson()
        repo.setViewMode(ExplorerViewMode.LIST)
        repo.setShowHidden(false)

        repo.importSettingsJson(json).getOrThrow()
        val restored = repo.current()
        assertEquals(ExplorerViewMode.GRID, restored.defaultViewMode)
        assertEquals(ExplorerSortField.SIZE, restored.defaultSortField)
        assertTrue(restored.defaultSortAscending)
        assertTrue(restored.showHiddenFiles)
        assertEquals(5, restored.lowStorageThresholdGb)
    }
}
