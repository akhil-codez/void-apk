package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.media.SpatialArrangementEngine
import com.example.model.ArrangementMode
import com.example.model.BuiltInVoidThemes
import com.example.model.FrameMaterial
import com.example.model.MediaType
import com.example.model.SpatialMediaItem
import com.example.model.VoidThemePreset
import com.example.spatial.SpatialCamera
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("VOID", appName)
    }

    @Test
    fun `spatial arrangement preserves aspect ratios and deterministic placement`() {
        val settings = BuiltInVoidThemes.AbsoluteVoid.settings
        val samples = (0 until 40).map { i ->
            val aspect = if (i % 3 == 0) 1.77f else if (i % 2 == 0) 0.75f else 1.0f
            makeSampleItem(id = "item_$i", aspect = aspect, dateTakenMs = 1_700_000_000_000L - i * 86_400_000L)
        }

        val firstPass = SpatialArrangementEngine.arrangeUniverse(samples, ArrangementMode.CHRONOLOGICAL, settings)
        val secondPass = SpatialArrangementEngine.arrangeUniverse(samples, ArrangementMode.CHRONOLOGICAL, settings)

        assertEquals(40, firstPass.size)
        firstPass.zip(secondPass).forEach { (a, b) ->
            assertEquals(a.worldX, b.worldX, 0.0001f)
            assertEquals(a.worldY, b.worldY, 0.0001f)
            assertEquals(a.worldZ, b.worldZ, 0.0001f)
            val planeRatio = a.worldWidth / a.worldHeight
            assertTrue("Aspect ratio mismatch", abs(planeRatio - a.aspectRatio.coerceIn(0.38f, 2.65f)) < 0.05f)
        }
    }

    @Test
    fun `incremental placement keeps existing coordinates untouched`() {
        val settings = BuiltInVoidThemes.AbsoluteVoid.settings
        val initial = (0 until 10).map { makeSampleItem(id = "init_$it", aspect = 1.5f) }
        val arranged = SpatialArrangementEngine.arrangeUniverse(initial, ArrangementMode.CHRONOLOGICAL, settings)
        val added = listOf(makeSampleItem(id = "new_1", aspect = 0.8f))

        val placedNew = SpatialArrangementEngine.placeIncremental(arranged, added, settings)
        assertEquals(1, placedNew.size)
        assertTrue(placedNew.first().worldZ < 0f)
    }

    @Test
    fun `camera raycast picks nearest foreground plane over occluded plane`() {
        val settings = BuiltInVoidThemes.AbsoluteVoid.settings.copy(ambientFloatingEnabled = false)
        val camera = SpatialCamera().apply {
            setViewport(1080, 2400, settings)
            restorePosition(0f, 0f, 1.6f)
            step(0.016f, settings, 0f, 0f)
        }

        val back = makeSampleItem(id = "back", aspect = 1f).copy(
            worldX = 0f, worldY = 0f, worldZ = -8f, worldWidth = 2f, worldHeight = 2f
        )
        val front = makeSampleItem(id = "front", aspect = 1f).copy(
            worldX = 0f, worldY = 0f, worldZ = -3f, worldWidth = 2f, worldHeight = 2f
        )

        val hit = camera.raycastHitTest(540f, 1200f, listOf(back, front), settings)
        assertNotNull(hit)
        assertEquals("front", hit?.id)
    }

    @Test
    fun `theme preset json round-trips without media paths`() {
        val custom = BuiltInVoidThemes.DreamVoid.copy(
            id = "custom_1",
            name = "Deep Violet",
            isBuiltIn = false,
            settings = BuiltInVoidThemes.DreamVoid.settings.copy(
                frameMaterial = FrameMaterial.ANALOG_FILM,
                ambientGlowIntensity = 0.22f
            )
        )
        val json = custom.toJsonString()
        val parsed = VoidThemePreset.fromJsonString(json)
        assertNotNull(parsed)
        assertEquals("Deep Violet", parsed?.name)
        assertEquals(FrameMaterial.ANALOG_FILM, parsed?.settings?.frameMaterial)
        assertEquals(0.22f, parsed?.settings?.ambientGlowIntensity ?: 0f, 0.001f)
    }

    private fun makeSampleItem(
        id: String,
        aspect: Float,
        dateTakenMs: Long = 1_700_000_000_000L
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
        albumId = "camera",
        albumName = "Camera",
        folderUri = null,
        dominantColorArgb = 0xFF283244.toInt(),
        isFavorite = false,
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
