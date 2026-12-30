package com.gongmu.app

import com.gongmu.app.data.SeedData
import com.gongmu.app.data.WatchCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchCatalogTest {
    @Test
    fun catalogHasEightStoriesWithTwoEpisodesEach() {
        val projects = SeedData.seed(1_798_588_800_000L).projects.associateBy { it.slug }

        assertEquals(16, WatchCatalog.clips.size)
        assertEquals(16, WatchCatalog.clips.map { it.id }.distinct().size)
        assertEquals(8, WatchCatalog.clips.map { it.projectSlug }.distinct().size)
        assertEquals(16, WatchCatalog.clips.map { it.videoName }.distinct().size)
        WatchCatalog.clips.forEach { clip ->
            val project = projects[clip.projectSlug]
            assertNotNull("Missing project for ${clip.id}", project)
            assertEquals(3, project!!.reelLines.size)
            assertTrue(clip.likeBase > 0)
            assertTrue(clip.commentBase > 0)
            assertTrue(clip.shareBase > 0)
            assertTrue(clip.headline.isNotBlank())
            assertTrue(clip.videoName.startsWith("watch_"))
        }
        projects.keys.forEach { slug ->
            val episodes = WatchCatalog.clipsForSlug(slug)
            assertEquals("Expected two playable episodes for $slug", 2, episodes.size)
            assertTrue(episodes.first().episodeLabel == "先导片" || episodes.first().episodeLabel == "第 1 集")
            assertEquals("第 2 集", episodes[1].episodeLabel)
            assertEquals(episodes[1].id, WatchCatalog.nextClip(episodes.first().id)?.id)
            assertEquals(null, WatchCatalog.nextClip(episodes[1].id))
        }
        assertEquals("watch_fog", WatchCatalog.clipForSlug("wu-yin-chang-an")?.id)
        assertEquals("watch_fog", WatchCatalog.clipById("watch_fog")?.id)
        assertEquals(3, WatchCatalog.captionsFor(WatchCatalog.clips[8], projects["wu-yin-chang-an"]!!).size)
    }

    @Test
    fun captionIndexSplitsClipIntoEqualThirdsAndClamps() {
        assertEquals(0, WatchCatalog.lineIndex(3, -500))
        assertEquals(0, WatchCatalog.lineIndex(3, 0))
        assertEquals(0, WatchCatalog.lineIndex(3, 3_999))
        assertEquals(1, WatchCatalog.lineIndex(3, 4_000))
        assertEquals(1, WatchCatalog.lineIndex(3, 7_999))
        assertEquals(2, WatchCatalog.lineIndex(3, 8_000))
        assertEquals(2, WatchCatalog.lineIndex(3, 99_000))
        assertEquals(0, WatchCatalog.lineIndex(0, 5_000))
        assertEquals(0, WatchCatalog.lineIndex(1, 5_000))
    }
}
