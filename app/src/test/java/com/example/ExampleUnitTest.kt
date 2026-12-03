package com.example

import com.example.data.media.SpatialArrangementEngine
import com.example.model.ArrangementMode
import com.example.model.BuiltInVoidThemes
import com.example.model.MediaType
import com.example.model.SpatialMediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ExampleUnitTest {

    @Test
    fun `spatial arrangement preserves aspect ratios and is deterministic`() {
        val settings = BuiltInVoidThemes.AbsoluteVoid.settings
        val samples = (0 until 50).map { i ->
            val aspect = when (i % 4) {
                0 -> 1.77f
                1 -> 0.75f
                2 -> 1.0f
                else -> 2.35f
            }
            makeSampleItem(id = "item_$i", aspect = aspect, dateTakenMs = 1_700_000_000_000L - i * 86_400_000L)
        }

        val firstPass = SpatialArrangementEngine.arrangeUniverse(samples, ArrangementMode.CHRONOLOGICAL, settings)
        val secondPass = SpatialArrangementEngine.arrangeUniverse(samples, ArrangementMode.CHRONOLOGICAL, settings)

        assertEquals(50, firstPass.size)
        firstPass.zip(secondPass).forEach { (a, b) ->
            assertEquals(a.worldX, b.worldX, 0.0001f)
            assertEquals(a.worldY, b.worldY, 0.0001f)
            assertEquals(a.worldZ, b.worldZ, 0.0001f)
            val planeRatio = a.worldWidth / a.worldHeight
            assertTrue("Aspect ratio mismatch", abs(planeRatio - a.aspectRatio.coerceIn(0.38f, 2.65f)) < 0.05f)
        }
    }

    @Test
    fun `all arrangement modes and incremental placement produce valid 3D coordinates`() {
        val settings = BuiltInVoidThemes.DreamVoid.settings
        val samples = (0 until 24).map { i ->
            makeSampleItem(
                id = "m_$i",
                aspect = 1.33f,
                albumName = if (i % 2 == 0) "Camera" else "Travel",
                dominantColor = if (i % 3 == 0) 0xFFE63946.toInt() else 0xFF457B9D.toInt(),
                isFavorite = i < 4
            )
        }

        ArrangementMode.entries.forEach { mode ->
            val arranged = SpatialArrangementEngine.arrangeUniverse(samples, mode, settings)
            assertEquals(24, arranged.size)
            assertTrue(arranged.all { it.worldZ < 0f && it.worldWidth > 0f && it.worldHeight > 0f })
        }

        val initial = SpatialArrangementEngine.arrangeUniverse(samples.take(10), ArrangementMode.CHRONOLOGICAL, settings)
        val placedNew = SpatialArrangementEngine.placeIncremental(initial, samples.drop(10), settings)
        assertEquals(14, placedNew.size)
        assertTrue(placedNew.all { it.worldZ < 0f })

        val clusters = SpatialArrangementEngine.computeOverviewClusters(initial)
        assertTrue(clusters.isNotEmpty())
    }

    private fun makeSampleItem(
        id: String,
        aspect: Float,
        dateTakenMs: Long = 1_700_000_000_000L,
        albumName: String = "Camera",
        dominantColor: Int = 0xFF283244.toInt(),
        isFavorite: Boolean = false
    ): SpatialMediaItem = SpatialMediaItem(
        id = id,
        uriString = "content://example/$id",
        displayName = "$id.jpg",
        mimeType = "image/jpeg",
        mediaType = MediaType.IMAGE,
        width = (1000 * aspect).toInt(),
        height = 1000,
        aspectRatio = aspect,
        orientationDeg = 0,
        sizeBytes = 102400L,
        dateTakenMs = dateTakenMs,
        durationMs = 0L,
        albumId = albumName.lowercase(),
        albumName = albumName,
        folderUri = null,
        dominantColorArgb = dominantColor,
        isFavorite = isFavorite,
        worldX = 0f,
        worldY = 0f,
        worldZ = -4f,
        worldWidth = 1.6f,
        worldHeight = 1.6f / aspect,
        rotationDegX = 0f,
        rotationDegY = 0f,
        rotationDegZ = 0f,
        depthLayer = 0.2f,
        phaseOffset = 0f
    )
}
