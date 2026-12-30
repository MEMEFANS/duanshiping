package com.gongmu.app

import android.app.Activity
import android.content.ClipboardManager
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.gongmu.app.data.SeedData
import com.gongmu.app.util.EXPORT_RETENTION_MS
import com.gongmu.app.util.MAX_CACHED_EXPORTS
import com.gongmu.app.util.clearExportCache
import com.gongmu.app.util.copyExportToClipboard
import com.gongmu.app.util.exportDirectory
import com.gongmu.app.util.pruneExportCache
import com.gongmu.app.util.safeExportFileStem
import com.gongmu.app.util.shareJsonExport
import com.gongmu.app.util.shareOrdersCsv
import com.gongmu.app.util.shareSupportersCsv
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/**
 * Export/share path: FileProvider scope, server-supplied slug sanitising,
 * cache cleanup/retention and clipboard sensitivity.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ExportShareSecurityTest {

    private lateinit var activity: Activity
    private lateinit var exportDir: File

    @Before
    fun setUp() {
        // FileProvider caches its PathStrategy in a process-wide static map keyed
        // only by authority. Robolectric gives every test method a fresh cacheDir,
        // so drop the cached strategy or later tests resolve against the first
        // test's temporary directory.
        resetFileProviderCache()
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        exportDir = exportDirectory(activity).canonicalFile
        exportDir.listFiles()?.forEach { it.delete() }
    }

    @Suppress("UNCHECKED_CAST")
    private fun resetFileProviderCache() {
        val field = FileProvider::class.java.getDeclaredField("sCache")
        field.isAccessible = true
        (field.get(null) as MutableMap<String, *>).clear()
    }

    @After
    fun tearDown() {
        exportDir.listFiles()?.forEach { it.delete() }
    }

    private fun nextSendIntent(): Intent {
        val chooser = shadowOf(activity).nextStartedActivity
        assertNotNull("share chooser should be started", chooser)
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val send = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull("chooser must wrap the ACTION_SEND intent", send)
        return send!!
    }

    @Suppress("DEPRECATION")
    private fun streamUri(intent: Intent): Uri {
        val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        assertNotNull("ACTION_SEND must carry a URI stream", uri)
        return uri!!
    }

    @Test
    fun hostileSlugCannotEscapeTheExportsDirectory() {
        val project = SeedData.seed().projects.first().copy(slug = "../../shared_prefs/gongmu_remote_session_v1")
        val result = shareSupportersCsv(activity, project)
        assertTrue("share should still succeed: ${result.exceptionOrNull()}", result.isSuccess)
        val file = result.getOrThrow()

        assertEquals("export must stay inside cache/exports", exportDir, file.canonicalFile.parentFile)
        assertFalse(file.name.contains(".."))
        assertFalse(file.name.contains("/"))
        assertFalse(file.name.contains("\\"))
        assertTrue(file.name.startsWith("supporters_"))
        assertTrue(file.name.endsWith(".csv"))
        assertEquals("etc_passwd", safeExportFileStem("../../../etc/passwd"))
        assertEquals("project", safeExportFileStem("../.."))
        assertEquals("wu-yin-chang-an", safeExportFileStem("wu-yin-chang-an"))

        val send = nextSendIntent()
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("text/csv", send.type)
        val uri = streamUri(send)
        assertEquals("content", uri.scheme)
        assertEquals("com.gongmu.app.fileprovider", uri.authority)
        assertTrue(uri.path.orEmpty().startsWith("/exports/"))
        // The grant is limited to the single FileProvider URI in ClipData.
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(1, send.clipData?.itemCount)
        assertEquals(uri, send.clipData?.getItemAt(0)?.uri)
    }

    @Test
    fun ordersCsvAlsoSanitisesTheSlug() {
        val project = SeedData.seed().projects.first().copy(slug = "a/b\\c:d*e?f")
        val result = shareOrdersCsv(activity, project)
        assertTrue("orders share failed: ${result.exceptionOrNull()}", result.isSuccess)
        val file = result.getOrThrow()
        assertEquals(exportDir, file.canonicalFile.parentFile)
        assertTrue(file.name.startsWith("orders_"))
        assertTrue(file.name.endsWith(".csv"))
        assertFalse(file.name.any { it == '/' || it == '\\' || it == ':' || it == '?' })
    }

    @Test
    fun jsonExportUsesSingleFileProviderGrantAndPrunesOldExports() {
        val old = File(exportDir, "gongmu-export-old.json").apply {
            writeText("old personal data")
            setLastModified(System.currentTimeMillis() - EXPORT_RETENTION_MS - 60_000)
        }
        val json = """{"formatVersion":1,"phone":"13900002222","orders":[{"id":"o_1"}]}"""
        val result = shareJsonExport(activity, json)
        assertTrue("json share failed: ${result.exceptionOrNull()}", result.isSuccess)
        val file = result.getOrThrow()
        assertEquals(exportDir, file.canonicalFile.parentFile)
        assertTrue(file.name.startsWith("gongmu-export-"))
        assertTrue(file.name.endsWith(".json"))
        assertEquals(json, file.readText())
        assertFalse("expired export must be pruned on the next export", old.exists())

        val send = nextSendIntent()
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("application/json", send.type)
        val uri = streamUri(send)
        assertEquals("content", uri.scheme)
        assertEquals("com.gongmu.app.fileprovider", uri.authority)
        assertTrue(uri.path.orEmpty().startsWith("/exports/"))
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(1, send.clipData?.itemCount)
        assertEquals(uri, send.clipData?.getItemAt(0)?.uri)

        clearExportCache(activity)
        assertEquals(0, exportDir.listFiles().orEmpty().size)
    }

    @Test
    fun exportCacheRetentionIsBoundedByAgeAndCount() {
        val now = 1_800_000_000_000L
        val stale = File(exportDir, "stale.json").apply {
            writeText("stale")
            setLastModified(now - EXPORT_RETENTION_MS - 1)
        }
        val recent = (1..MAX_CACHED_EXPORTS + 2).map { index ->
            File(exportDir, "recent-$index.csv").apply {
                writeText("data-$index")
                setLastModified(now - index * 1_000L)
            }
        }
        pruneExportCache(activity, now)

        assertFalse(stale.exists())
        val remaining = exportDir.listFiles().orEmpty().map { it.name }.toSet()
        assertEquals(MAX_CACHED_EXPORTS, remaining.size)
        assertTrue("newest file must be kept", "recent-1.csv" in remaining)
        assertFalse("oldest file beyond the count cap must be dropped", "recent-${MAX_CACHED_EXPORTS + 2}.csv" in remaining)
        assertEquals(MAX_CACHED_EXPORTS, recent.count { it.exists() })
    }

    @Test
    fun clipboardFallbackMarksTheAccountExportAsSensitive() {
        val json = """{"formatVersion":1,"phone":"13900002222"}"""
        copyExportToClipboard(activity, json)
        val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = clipboard.primaryClip
        assertNotNull(clip)
        assertEquals(json, clip!!.getItemAt(0).text.toString())
        val extras = clip.description.extras
        assertNotNull("Android 13+ clipboard description should carry extras", extras)
        assertTrue(
            "sensitive flag must suppress the Android 13+ clipboard preview",
            extras!!.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false),
        )
    }
}
