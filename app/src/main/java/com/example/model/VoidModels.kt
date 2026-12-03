package com.example.model

import androidx.compose.runtime.Immutable
import org.json.JSONObject

enum class MediaType {
    IMAGE,
    VIDEO
}

enum class FrameMaterial(val label: String) {
    SPATIAL_GLASS("Spatial Glass"),
    FRAMELESS("Frameless"),
    PHOTOGRAPHIC_PRINT("Photographic Print"),
    ANALOG_FILM("Analog Film")
}

enum class ArrangementMode(val label: String) {
    CHRONOLOGICAL("Chronological"),
    ALBUM_CLUSTERS("Album Clusters"),
    COLOR_SPECTRUM("Color Spectrum"),
    CURATED_RANDOM("Curated Drift"),
    FAVORITES_FOCUSED("Favorites Focus")
}

enum class QualityPreset(val label: String, val maxVisible: Int, val textureLodBoost: Int) {
    AUTOMATIC("Automatic", 96, 0),
    BATTERY_SAVER("Battery Saver", 48, -1),
    BALANCED("Balanced", 84, 0),
    HIGH("High Quality", 120, 1),
    MAXIMUM("Maximum Quality", 160, 1)
}

enum class TypographyStyle(val label: String) {
    ARCHITECTURAL("Space Grotesk"),
    MODERN_SANS("Inter"),
    MONOSPACE("Mono")
}

@Immutable
data class SpatialMediaItem(
    val id: String,
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val mediaType: MediaType,
    val width: Int,
    val height: Int,
    val aspectRatio: Float,
    val orientationDeg: Int,
    val sizeBytes: Long,
    val dateTakenMs: Long,
    val durationMs: Long,
    val albumId: String,
    val albumName: String,
    val folderUri: String?,
    val dominantColorArgb: Int,
    val isFavorite: Boolean,
    val worldX: Float,
    val worldY: Float,
    val worldZ: Float,
    val worldWidth: Float,
    val worldHeight: Float,
    val rotationDegX: Float,
    val rotationDegY: Float,
    val rotationDegZ: Float,
    val depthLayer: Float,
    val phaseOffset: Float
)

@Immutable
data class AlbumUniverse(
    val id: String,
    val name: String,
    val count: Int,
    val folderUri: String? = null,
    val isVirtual: Boolean = false
)

@Immutable
data class SpatialCluster(
    val id: String,
    val label: String,
    val centerX: Float,
    val centerY: Float,
    val centerZ: Float,
    val itemCount: Int
)

@Immutable
data class FolderSource(
    val treeUri: String,
    val displayName: String,
    val isEnabled: Boolean = true,
    val itemCount: Int = 0
)

@Immutable
data class ExifMetadata(
    val cameraMake: String? = null,
    val cameraModel: String? = null,
    val aperture: String? = null,
    val shutterSpeed: String? = null,
    val iso: String? = null,
    val focalLength: String? = null
)

@Immutable
data class VoidSettings(
    // Environment
    val backgroundColorArgb: Int = 0xFF030305.toInt(),
    val amoledBlack: Boolean = false,
    val ambientGlowColorArgb: Int = 0xFF9EA8D8.toInt(),
    val ambientGlowIntensity: Float = 0.16f,
    val atmosphericDiffusion: Float = 0.56f,
    val vignetteIntensity: Float = 0.38f,
    val depthFogIntensity: Float = 0.68f,
    val backgroundLighting: Boolean = true,
    val dynamicMediaGlow: Boolean = true,

    // Spatial
    val spatialDepthScale: Float = 1.0f,
    val photoDensity: Float = 1.0f,
    val photoSizeScale: Float = 1.0f,
    val photoSpacingScale: Float = 1.0f,
    val depthDistribution: Float = 0.72f,
    val maxVisiblePhotos: Int = 96,
    val perspectiveStrength: Float = 1.0f,
    val cameraFovDeg: Float = 54f,
    val photoRotationScale: Float = 0.72f,
    val arrangementMode: ArrangementMode = ArrangementMode.CHRONOLOGICAL,

    // Motion
    val touchParallaxIntensity: Float = 1.0f,
    val gyroParallaxIntensity: Float = 0.75f,
    val gyroEnabled: Boolean = true,
    val cameraSpeed: Float = 1.0f,
    val cameraInertia: Float = 0.88f,
    val zoomSensitivity: Float = 1.0f,
    val ambientFloatingEnabled: Boolean = true,
    val ambientFloatingIntensity: Float = 0.35f,
    val ambientFloatingSpeed: Float = 0.45f,
    val transitionDurationMs: Int = 480,
    val motionSmoothing: Float = 0.85f,
    val reducedMotion: Boolean = false,

    // Photograph Material
    val frameMaterial: FrameMaterial = FrameMaterial.SPATIAL_GLASS,
    val frameThickness: Float = 0.52f,
    val cornerRadius: Float = 0.36f,
    val glassTintArgb: Int = 0xFFE8DCFF.toInt(),
    val glassReflectionIntensity: Float = 0.55f,
    val edgeHighlightIntensity: Float = 0.85f,
    val photoBrightness: Float = 1.0f,
    val distanceFading: Float = 0.74f,
    val depthOfFieldEnabled: Boolean = true,

    // Interface
    val showBranding: Boolean = true,
    val showSignature: Boolean = true,
    val creatorSignature: String = "Memories without boundaries",
    val showSearchIcon: Boolean = true,
    val showAlbumLabel: Boolean = true,
    val showMediaCount: Boolean = true,
    val showGestureHints: Boolean = false,
    val autoHideInterface: Boolean = false,
    val iconOpacity: Float = 0.88f,
    val typographyStyle: TypographyStyle = TypographyStyle.ARCHITECTURAL,
    val hapticFeedback: Boolean = true,

    // Performance
    val qualityPreset: QualityPreset = QualityPreset.AUTOMATIC,

    // Theme & Session
    val activeThemeId: String = "absolute_void",
    val activeThemeName: String = "Absolute Void — Spatial Glass",
    val activeAlbumId: String = ALBUM_ALL_ID
) {
    fun toJsonString(): String {
        val json = JSONObject()
        json.put("backgroundColorArgb", backgroundColorArgb)
        json.put("amoledBlack", amoledBlack)
        json.put("ambientGlowColorArgb", ambientGlowColorArgb)
        json.put("ambientGlowIntensity", ambientGlowIntensity.toDouble())
        json.put("atmosphericDiffusion", atmosphericDiffusion.toDouble())
        json.put("vignetteIntensity", vignetteIntensity.toDouble())
        json.put("depthFogIntensity", depthFogIntensity.toDouble())
        json.put("backgroundLighting", backgroundLighting)
        json.put("dynamicMediaGlow", dynamicMediaGlow)
        json.put("spatialDepthScale", spatialDepthScale.toDouble())
        json.put("photoDensity", photoDensity.toDouble())
        json.put("photoSizeScale", photoSizeScale.toDouble())
        json.put("photoSpacingScale", photoSpacingScale.toDouble())
        json.put("depthDistribution", depthDistribution.toDouble())
        json.put("maxVisiblePhotos", maxVisiblePhotos)
        json.put("perspectiveStrength", perspectiveStrength.toDouble())
        json.put("cameraFovDeg", cameraFovDeg.toDouble())
        json.put("photoRotationScale", photoRotationScale.toDouble())
        json.put("arrangementMode", arrangementMode.name)
        json.put("touchParallaxIntensity", touchParallaxIntensity.toDouble())
        json.put("gyroParallaxIntensity", gyroParallaxIntensity.toDouble())
        json.put("gyroEnabled", gyroEnabled)
        json.put("cameraSpeed", cameraSpeed.toDouble())
        json.put("cameraInertia", cameraInertia.toDouble())
        json.put("zoomSensitivity", zoomSensitivity.toDouble())
        json.put("ambientFloatingEnabled", ambientFloatingEnabled)
        json.put("ambientFloatingIntensity", ambientFloatingIntensity.toDouble())
        json.put("ambientFloatingSpeed", ambientFloatingSpeed.toDouble())
        json.put("transitionDurationMs", transitionDurationMs)
        json.put("motionSmoothing", motionSmoothing.toDouble())
        json.put("reducedMotion", reducedMotion)
        json.put("frameMaterial", frameMaterial.name)
        json.put("frameThickness", frameThickness.toDouble())
        json.put("cornerRadius", cornerRadius.toDouble())
        json.put("glassTintArgb", glassTintArgb)
        json.put("glassReflectionIntensity", glassReflectionIntensity.toDouble())
        json.put("edgeHighlightIntensity", edgeHighlightIntensity.toDouble())
        json.put("photoBrightness", photoBrightness.toDouble())
        json.put("distanceFading", distanceFading.toDouble())
        json.put("depthOfFieldEnabled", depthOfFieldEnabled)
        json.put("showBranding", showBranding)
        json.put("showSignature", showSignature)
        json.put("creatorSignature", creatorSignature)
        json.put("showSearchIcon", showSearchIcon)
        json.put("showAlbumLabel", showAlbumLabel)
        json.put("showMediaCount", showMediaCount)
        json.put("showGestureHints", showGestureHints)
        json.put("autoHideInterface", autoHideInterface)
        json.put("iconOpacity", iconOpacity.toDouble())
        json.put("typographyStyle", typographyStyle.name)
        json.put("hapticFeedback", hapticFeedback)
        json.put("qualityPreset", qualityPreset.name)
        json.put("activeThemeId", activeThemeId)
        json.put("activeThemeName", activeThemeName)
        return json.toString(2)
    }

    companion object {
        const val ALBUM_ALL_ID = "__all__"
        const val ALBUM_FAVORITES_ID = "__favorites__"
        const val ALBUM_VIDEOS_ID = "__videos__"

        fun fromJsonString(raw: String, fallback: VoidSettings = VoidSettings()): VoidSettings {
            val json = JSONObject(raw)
            fun optFloat(key: String, def: Float): Float =
                if (json.has(key)) json.optDouble(key, def.toDouble()).toFloat() else def

            val arrangement = ArrangementMode.entries.find {
                it.name == json.optString("arrangementMode")
            } ?: fallback.arrangementMode

            val material = FrameMaterial.entries.find {
                it.name == json.optString("frameMaterial")
            } ?: fallback.frameMaterial

            val typo = TypographyStyle.entries.find {
                it.name == json.optString("typographyStyle")
            } ?: fallback.typographyStyle

            val quality = QualityPreset.entries.find {
                it.name == json.optString("qualityPreset")
            } ?: fallback.qualityPreset

            return fallback.copy(
                backgroundColorArgb = json.optInt("backgroundColorArgb", fallback.backgroundColorArgb),
                amoledBlack = json.optBoolean("amoledBlack", fallback.amoledBlack),
                ambientGlowColorArgb = json.optInt("ambientGlowColorArgb", fallback.ambientGlowColorArgb),
                ambientGlowIntensity = optFloat("ambientGlowIntensity", fallback.ambientGlowIntensity).coerceIn(0f, 0.5f),
                atmosphericDiffusion = optFloat("atmosphericDiffusion", fallback.atmosphericDiffusion).coerceIn(0f, 1f),
                vignetteIntensity = optFloat("vignetteIntensity", fallback.vignetteIntensity).coerceIn(0f, 1f),
                depthFogIntensity = optFloat("depthFogIntensity", fallback.depthFogIntensity).coerceIn(0f, 1f),
                backgroundLighting = json.optBoolean("backgroundLighting", fallback.backgroundLighting),
                dynamicMediaGlow = json.optBoolean("dynamicMediaGlow", fallback.dynamicMediaGlow),
                spatialDepthScale = optFloat("spatialDepthScale", fallback.spatialDepthScale).coerceIn(0.4f, 1.6f),
                photoDensity = optFloat("photoDensity", fallback.photoDensity).coerceIn(0.4f, 1.4f),
                photoSizeScale = optFloat("photoSizeScale", fallback.photoSizeScale).coerceIn(0.6f, 1.5f),
                photoSpacingScale = optFloat("photoSpacingScale", fallback.photoSpacingScale).coerceIn(0.6f, 1.8f),
                depthDistribution = optFloat("depthDistribution", fallback.depthDistribution).coerceIn(0.2f, 1.0f),
                maxVisiblePhotos = json.optInt("maxVisiblePhotos", fallback.maxVisiblePhotos).coerceIn(24, 180),
                perspectiveStrength = optFloat("perspectiveStrength", fallback.perspectiveStrength).coerceIn(0.5f, 1.5f),
                cameraFovDeg = optFloat("cameraFovDeg", fallback.cameraFovDeg).coerceIn(38f, 74f),
                photoRotationScale = optFloat("photoRotationScale", fallback.photoRotationScale).coerceIn(0f, 1f),
                arrangementMode = arrangement,
                touchParallaxIntensity = optFloat("touchParallaxIntensity", fallback.touchParallaxIntensity).coerceIn(0.2f, 1.5f),
                gyroParallaxIntensity = optFloat("gyroParallaxIntensity", fallback.gyroParallaxIntensity).coerceIn(0f, 1.4f),
                gyroEnabled = json.optBoolean("gyroEnabled", fallback.gyroEnabled),
                cameraSpeed = optFloat("cameraSpeed", fallback.cameraSpeed).coerceIn(0.4f, 1.8f),
                cameraInertia = optFloat("cameraInertia", fallback.cameraInertia).coerceIn(0.5f, 0.96f),
                zoomSensitivity = optFloat("zoomSensitivity", fallback.zoomSensitivity).coerceIn(0.4f, 1.8f),
                ambientFloatingEnabled = json.optBoolean("ambientFloatingEnabled", fallback.ambientFloatingEnabled),
                ambientFloatingIntensity = optFloat("ambientFloatingIntensity", fallback.ambientFloatingIntensity).coerceIn(0f, 1f),
                ambientFloatingSpeed = optFloat("ambientFloatingSpeed", fallback.ambientFloatingSpeed).coerceIn(0.1f, 1.2f),
                transitionDurationMs = json.optInt("transitionDurationMs", fallback.transitionDurationMs).coerceIn(180, 900),
                motionSmoothing = optFloat("motionSmoothing", fallback.motionSmoothing).coerceIn(0.2f, 0.98f),
                reducedMotion = json.optBoolean("reducedMotion", fallback.reducedMotion),
                frameMaterial = material,
                frameThickness = optFloat("frameThickness", fallback.frameThickness).coerceIn(0.1f, 1f),
                cornerRadius = optFloat("cornerRadius", fallback.cornerRadius).coerceIn(0f, 1f),
                glassTintArgb = json.optInt("glassTintArgb", fallback.glassTintArgb),
                glassReflectionIntensity = optFloat("glassReflectionIntensity", fallback.glassReflectionIntensity).coerceIn(0f, 1f),
                edgeHighlightIntensity = optFloat("edgeHighlightIntensity", fallback.edgeHighlightIntensity).coerceIn(0f, 1f),
                photoBrightness = optFloat("photoBrightness", fallback.photoBrightness).coerceIn(0.6f, 1.3f),
                distanceFading = optFloat("distanceFading", fallback.distanceFading).coerceIn(0.1f, 1f),
                depthOfFieldEnabled = json.optBoolean("depthOfFieldEnabled", fallback.depthOfFieldEnabled),
                showBranding = json.optBoolean("showBranding", fallback.showBranding),
                showSignature = json.optBoolean("showSignature", fallback.showSignature),
                creatorSignature = json.optString("creatorSignature", fallback.creatorSignature),
                showSearchIcon = json.optBoolean("showSearchIcon", fallback.showSearchIcon),
                showAlbumLabel = json.optBoolean("showAlbumLabel", fallback.showAlbumLabel),
                showMediaCount = json.optBoolean("showMediaCount", fallback.showMediaCount),
                showGestureHints = json.optBoolean("showGestureHints", fallback.showGestureHints),
                autoHideInterface = json.optBoolean("autoHideInterface", fallback.autoHideInterface),
                iconOpacity = optFloat("iconOpacity", fallback.iconOpacity).coerceIn(0.3f, 1f),
                typographyStyle = typo,
                hapticFeedback = json.optBoolean("hapticFeedback", fallback.hapticFeedback),
                qualityPreset = quality,
                activeThemeId = json.optString("activeThemeId", fallback.activeThemeId),
                activeThemeName = json.optString("activeThemeName", fallback.activeThemeName)
            )
        }
    }
}

@Immutable
data class VoidThemePreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val isBuiltIn: Boolean,
    val settings: VoidSettings
) {
    fun toJsonString(): String {
        val json = JSONObject()
        json.put("id", id)
        json.put("name", name)
        json.put("subtitle", subtitle)
        json.put("settings", JSONObject(settings.toJsonString()))
        return json.toString(2)
    }

    companion object {
        fun fromJsonString(raw: String): VoidThemePreset? {
            return runCatching {
                val json = JSONObject(raw)
                val settingsObj = json.optJSONObject("settings") ?: json
                val parsed = VoidSettings.fromJsonString(settingsObj.toString())
                val id = json.optString("id").ifBlank { "custom_${System.currentTimeMillis()}" }
                val name = json.optString("name").ifBlank { parsed.activeThemeName.ifBlank { "Custom Void" } }
                val subtitle = json.optString("subtitle").ifBlank { "Custom theme" }
                VoidThemePreset(
                    id = id,
                    name = name,
                    subtitle = subtitle,
                    isBuiltIn = false,
                    settings = parsed.copy(activeThemeId = id, activeThemeName = name)
                )
            }.getOrNull()
        }
    }
}

object BuiltInVoidThemes {
    val AbsoluteVoid = VoidThemePreset(
        id = "absolute_void",
        name = "Absolute Void — Spatial Glass",
        subtitle = "Near-black dimension · optical glass",
        isBuiltIn = true,
        settings = VoidSettings(
            backgroundColorArgb = 0xFF030305.toInt(),
            amoledBlack = false,
            ambientGlowColorArgb = 0xFF9EA8D8.toInt(),
            ambientGlowIntensity = 0.16f,
            atmosphericDiffusion = 0.56f,
            frameMaterial = FrameMaterial.SPATIAL_GLASS,
            glassTintArgb = 0xFFE8DCFF.toInt(),
            glassReflectionIntensity = 0.55f,
            edgeHighlightIntensity = 0.85f,
            photoRotationScale = 0.72f,
            activeThemeId = "absolute_void",
            activeThemeName = "Absolute Void — Spatial Glass"
        )
    )

    val DreamVoid = VoidThemePreset(
        id = "dream_void",
        name = "Dream Void",
        subtitle = "Black-violet · soft lavender diffusion",
        isBuiltIn = true,
        settings = VoidSettings(
            backgroundColorArgb = 0xFF07050D.toInt(),
            amoledBlack = false,
            ambientGlowColorArgb = 0xFFA78BFA.toInt(),
            ambientGlowIntensity = 0.16f,
            atmosphericDiffusion = 0.62f,
            frameMaterial = FrameMaterial.SPATIAL_GLASS,
            glassTintArgb = 0xFFE9D8FD.toInt(),
            glassReflectionIntensity = 0.44f,
            ambientFloatingIntensity = 0.46f,
            ambientFloatingSpeed = 0.36f,
            activeThemeId = "dream_void",
            activeThemeName = "Dream Void"
        )
    )

    val MidnightVoid = VoidThemePreset(
        id = "midnight_void",
        name = "Midnight Void",
        subtitle = "Deep navy · restrained cobalt light",
        isBuiltIn = true,
        settings = VoidSettings(
            backgroundColorArgb = 0xFF040812.toInt(),
            amoledBlack = false,
            ambientGlowColorArgb = 0xFF60A5FA.toInt(),
            ambientGlowIntensity = 0.14f,
            vignetteIntensity = 0.42f,
            frameMaterial = FrameMaterial.SPATIAL_GLASS,
            glassTintArgb = 0xFFD6E6FF.toInt(),
            edgeHighlightIntensity = 0.58f,
            activeThemeId = "midnight_void",
            activeThemeName = "Midnight Void"
        )
    )

    val WhiteVoid = VoidThemePreset(
        id = "white_void",
        name = "White Void",
        subtitle = "Infinite luminous white · soft depth",
        isBuiltIn = true,
        settings = VoidSettings(
            backgroundColorArgb = 0xFFF6F6F8.toInt(),
            amoledBlack = false,
            ambientGlowColorArgb = 0xFFD4D8E2.toInt(),
            ambientGlowIntensity = 0.18f,
            depthFogIntensity = 0.55f,
            vignetteIntensity = 0.12f,
            frameMaterial = FrameMaterial.SPATIAL_GLASS,
            glassTintArgb = 0xFF1F232C.toInt(),
            glassReflectionIntensity = 0.22f,
            edgeHighlightIntensity = 0.35f,
            activeThemeId = "white_void",
            activeThemeName = "White Void"
        )
    )

    val NostalgicVoid = VoidThemePreset(
        id = "nostalgic_void",
        name = "Nostalgic Void",
        subtitle = "Warm obsidian · archival print",
        isBuiltIn = true,
        settings = VoidSettings(
            backgroundColorArgb = 0xFF0C0A08.toInt(),
            amoledBlack = false,
            ambientGlowColorArgb = 0xFFD6B894.toInt(),
            ambientGlowIntensity = 0.13f,
            frameMaterial = FrameMaterial.PHOTOGRAPHIC_PRINT,
            frameThickness = 0.55f,
            cornerRadius = 0.12f,
            ambientFloatingSpeed = 0.32f,
            activeThemeId = "nostalgic_void",
            activeThemeName = "Nostalgic Void"
        )
    )

    val PureAmoled = VoidThemePreset(
        id = "pure_amoled",
        name = "Pure AMOLED",
        subtitle = "True black · frameless simplicity",
        isBuiltIn = true,
        settings = VoidSettings(
            backgroundColorArgb = 0xFF000000.toInt(),
            amoledBlack = true,
            ambientGlowColorArgb = 0xFF000000.toInt(),
            ambientGlowIntensity = 0f,
            backgroundLighting = false,
            vignetteIntensity = 0f,
            frameMaterial = FrameMaterial.FRAMELESS,
            cornerRadius = 0.18f,
            edgeHighlightIntensity = 0f,
            glassReflectionIntensity = 0f,
            activeThemeId = "pure_amoled",
            activeThemeName = "Pure AMOLED"
        )
    )

    val all: List<VoidThemePreset> = listOf(
        AbsoluteVoid,
        DreamVoid,
        MidnightVoid,
        WhiteVoid,
        NostalgicVoid,
        PureAmoled
    )
}
