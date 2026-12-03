package com.example.spatial

import android.graphics.Bitmap
import android.graphics.Color
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import com.example.data.media.ThumbnailPipeline
import com.example.model.FrameMaterial
import com.example.model.MediaType
import com.example.model.QualityPreset
import com.example.model.SpatialMediaItem
import com.example.model.VoidSettings
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Genuine OpenGL ES 3.0 spatial rendering engine for VOID.
 * Projects physical 3D textured photograph planes with hardware depth occlusion,
 * SDF rounded optical glass / print / film materials, distance fog, ambient glow, and culling.
 */
class VoidRenderer(
    private val camera: SpatialCamera,
    private val gyroController: GyroParallaxController,
    private val thumbnailPipeline: ThumbnailPipeline,
    private val onCameraIdleReport: (Float, Float, Float, Boolean, Boolean) -> Unit
) : GLSurfaceView.Renderer {

    @Volatile
    var items: List<SpatialMediaItem> = emptyList()

    @Volatile
    var settings: VoidSettings = VoidSettings()

    @Volatile
    var selectedIds: Set<String> = emptySet()

    @Volatile
    var searchMatchingIds: Set<String>? = null

    @Volatile
    var albumTransitionFade: Float = 1f

    @Volatile
    var visibleItemsSnapshot: List<SpatialMediaItem> = emptyList()
        private set

    private var bgProgram = 0
    private var planeProgram = 0
    private var quadVao = 0
    private var quadVbo = 0
    private var bgQuadVao = 0
    private var bgQuadVbo = 0
    private var placeholderTexId = 0

    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    // GPU Texture Cache (LRU ordered by LinkedHashMap accessOrder = true)
    private data class GpuTexEntry(val texId: Int, val lod: Int)
    private val gpuTextures = object : LinkedHashMap<String, GpuTexEntry>(160, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, GpuTexEntry>?): Boolean {
            if (size > MAX_GPU_TEXTURES && eldest != null) {
                pendingDeletes.add(eldest.value.texId)
                return true
            }
            return false
        }
    }

    private data class PendingUpload(val id: String, val lod: Int, val bitmap: Bitmap)
    private val pendingUploads = ConcurrentLinkedQueue<PendingUpload>()
    private val pendingDeletes = ConcurrentLinkedQueue<Int>()

    private var lastFrameNs = 0L
    private var lastReportTimeNs = 0L
    private var smoothGlowR = 0.72f
    private var smoothGlowG = 0.77f
    private var smoothGlowB = 0.86f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        gpuTextures.clear()
        pendingUploads.clear()
        pendingDeletes.clear()

        bgProgram = buildProgram(BG_VERTEX_SHADER, BG_FRAGMENT_SHADER)
        planeProgram = buildProgram(PLANE_VERTEX_SHADER, PLANE_FRAGMENT_SHADER)
        initQuadGeometry()
        placeholderTexId = createPlaceholderTexture()
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        camera.setViewport(width, height, settings)
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowNs = System.nanoTime()
        val dtSec = if (lastFrameNs == 0L) 0.016f else ((nowNs - lastFrameNs) / 1_000_000_000f)
        lastFrameNs = nowNs

        val currentSettings = settings
        camera.setViewport(camera.viewportWidth, camera.viewportHeight, currentSettings)
        camera.step(dtSec, currentSettings, gyroController.offsetX, gyroController.offsetY)

        processPendingTextureQueues()

        val bgArgb = if (currentSettings.amoledBlack) 0xFF000000.toInt() else currentSettings.backgroundColorArgb
        val bgR = Color.red(bgArgb) / 255f
        val bgG = Color.green(bgArgb) / 255f
        val bgB = Color.blue(bgArgb) / 255f

        GLES30.glClearColor(bgR, bgG, bgB, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val currentItems = items
        val visible = cullAndSortVisible(currentItems, currentSettings)
        visibleItemsSnapshot = visible

        // Derive subtle ambient glow from focused/nearest memory if enabled
        updateAmbientGlowTarget(visible, currentSettings)

        // 1. Background atmosphere pass (no depth write)
        drawBackgroundPass(bgR, bgG, bgB, currentSettings)

        // 2. Opaque & optical glass 3D plane pass (depth test enabled)
        if (visible.isNotEmpty()) {
            drawPlanesPass(visible, bgR, bgG, bgB, currentSettings)
        }

        // Report camera state periodically (~10Hz) for subtle HUD indicators (Recenter / Overview)
        if (nowNs - lastReportTimeNs > 100_000_000L) {
            lastReportTimeNs = nowNs
            onCameraIdleReport(
                camera.x,
                camera.y,
                camera.z,
                camera.isMovedFromHome(),
                camera.isOverviewZoom()
            )
        }
    }

    private fun processPendingTextureQueues() {
        while (true) {
            val delId = pendingDeletes.poll() ?: break
            GLES30.glDeleteTextures(1, intArrayOf(delId), 0)
        }

        var uploads = 0
        while (uploads < 3) {
            val upload = pendingUploads.poll() ?: break
            if (upload.bitmap.isRecycled) continue
            val existing = gpuTextures[upload.id]
            if (existing != null && existing.lod >= upload.lod) continue
            val texId = uploadBitmapTexture(upload.bitmap, existing?.texId ?: 0)
            if (texId != 0) {
                gpuTextures[upload.id] = GpuTexEntry(texId, upload.lod)
            }
            uploads++
        }
    }

    private fun cullAndSortVisible(
        source: List<SpatialMediaItem>,
        s: VoidSettings
    ): List<SpatialMediaItem> {
        if (source.isEmpty()) return emptyList()

        val maxCount = when (s.qualityPreset) {
            QualityPreset.AUTOMATIC -> s.maxVisiblePhotos.coerceIn(32, 120)
            else -> min(s.maxVisiblePhotos, s.qualityPreset.maxVisible)
        }

        val maxDist = (30f * s.spatialDepthScale).coerceAtLeast(18f)
        val aspect = camera.viewportWidth.toFloat() / max(1, camera.viewportHeight).toFloat()
        val halfFovTan = kotlin.math.tan(Math.toRadians((s.cameraFovDeg * 0.65).toDouble())).toFloat()

        // Filter items in front of near clip and within frustum cone
        val inFrustum = ArrayList<Pair<SpatialMediaItem, Float>>(min(source.size, maxCount * 2))
        for (item in source) {
            val dz = camera.z - item.worldZ
            if (dz < 0.25f || dz > maxDist + 14f) continue
            val lateralLimitY = dz * halfFovTan + item.worldHeight * 1.1f
            val lateralLimitX = lateralLimitY * aspect + item.worldWidth * 1.1f
            val dx = abs(item.worldX - camera.x)
            val dy = abs(item.worldY - camera.y)
            if (dx > lateralLimitX || dy > lateralLimitY) continue

            val distSq = dx * dx + dy * dy + dz * dz
            inFrustum.add(item to distSq)
        }

        // Sort near-to-far for early-Z occlusion efficiency
        inFrustum.sortBy { it.second }
        val limit = min(maxCount, inFrustum.size)
        val result = ArrayList<SpatialMediaItem>(limit)
        for (i in 0 until limit) {
            result.add(inFrustum[i].first)
        }
        return result
    }

    private fun updateAmbientGlowTarget(visible: List<SpatialMediaItem>, s: VoidSettings) {
        val baseGlow = s.ambientGlowColorArgb
        var targetR = Color.red(baseGlow) / 255f
        var targetG = Color.green(baseGlow) / 255f
        var targetB = Color.blue(baseGlow) / 255f

        if (s.dynamicMediaGlow && visible.isNotEmpty()) {
            val anchor = camera.focusedItemId?.let { fid -> visible.find { it.id == fid } } ?: visible.first()
            val c = anchor.dominantColorArgb
            val mr = Color.red(c) / 255f
            val mg = Color.green(c) / 255f
            val mb = Color.blue(c) / 255f
            val blend = if (camera.focusedItemId != null) 0.65f else 0.35f
            targetR = targetR * (1f - blend) + mr * blend
            targetG = targetG * (1f - blend) + mg * blend
            targetB = targetB * (1f - blend) + mb * blend
        }

        smoothGlowR += (targetR - smoothGlowR) * 0.06f
        smoothGlowG += (targetG - smoothGlowG) * 0.06f
        smoothGlowB += (targetB - smoothGlowB) * 0.06f
    }

    private fun drawBackgroundPass(bgR: Float, bgG: Float, bgB: Float, s: VoidSettings) {
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(bgProgram)
        GLES30.glBindVertexArray(bgQuadVao)

        val glowStrength = if (s.backgroundLighting && !s.amoledBlack) {
            s.ambientGlowIntensity * albumTransitionFade
        } else {
            0f
        }

        GLES30.glUniform3f(GLES30.glGetUniformLocation(bgProgram, "uBgColor"), bgR, bgG, bgB)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(bgProgram, "uGlowColor"), smoothGlowR, smoothGlowG, smoothGlowB)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(bgProgram, "uGlowIntensity"), glowStrength)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(bgProgram, "uDiffusion"), s.atmosphericDiffusion)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(bgProgram, "uVignette"), if (s.amoledBlack) 0f else s.vignetteIntensity)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(bgProgram, "uGyroOffset"), gyroController.offsetX, gyroController.offsetY)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(bgProgram, "uAspect"), camera.viewportWidth.toFloat() / max(1, camera.viewportHeight))

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindVertexArray(0)
        GLES30.glDepthMask(true)
    }

    private fun drawPlanesPass(
        visible: List<SpatialMediaItem>,
        bgR: Float,
        bgG: Float,
        bgB: Float,
        s: VoidSettings
    ) {
        GLES30.glUseProgram(planeProgram)
        GLES30.glBindVertexArray(quadVao)

        val uMvp = GLES30.glGetUniformLocation(planeProgram, "uMvpMatrix")
        val uTex = GLES30.glGetUniformLocation(planeProgram, "uTexture")
        val uHasTex = GLES30.glGetUniformLocation(planeProgram, "uHasTexture")
        val uDomColor = GLES30.glGetUniformLocation(planeProgram, "uDominantColor")
        val uBgColor = GLES30.glGetUniformLocation(planeProgram, "uBgColor")
        val uGlassTint = GLES30.glGetUniformLocation(planeProgram, "uGlassTint")
        val uMaterial = GLES30.glGetUniformLocation(planeProgram, "uMaterialType")
        val uFrameThick = GLES30.glGetUniformLocation(planeProgram, "uFrameThickness")
        val uCornerRadius = GLES30.glGetUniformLocation(planeProgram, "uCornerRadius")
        val uReflection = GLES30.glGetUniformLocation(planeProgram, "uReflectionIntensity")
        val uEdgeHighlight = GLES30.glGetUniformLocation(planeProgram, "uEdgeHighlight")
        val uBrightness = GLES30.glGetUniformLocation(planeProgram, "uBrightness")
        val uFogAmount = GLES30.glGetUniformLocation(planeProgram, "uFogAmount")
        val uSoftness = GLES30.glGetUniformLocation(planeProgram, "uDofSoftness")
        val uFadeAlpha = GLES30.glGetUniformLocation(planeProgram, "uFadeAlpha")
        val uIsVideo = GLES30.glGetUniformLocation(planeProgram, "uIsVideo")
        val uIsSelected = GLES30.glGetUniformLocation(planeProgram, "uIsSelected")
        val uAspect = GLES30.glGetUniformLocation(planeProgram, "uPlaneAspect")
        val uGyro = GLES30.glGetUniformLocation(planeProgram, "uGyroOffset")

        val glassR = Color.red(s.glassTintArgb) / 255f
        val glassG = Color.green(s.glassTintArgb) / 255f
        val glassB = Color.blue(s.glassTintArgb) / 255f
        val materialInt = when (s.frameMaterial) {
            FrameMaterial.SPATIAL_GLASS -> 0
            FrameMaterial.FRAMELESS -> 1
            FrameMaterial.PHOTOGRAPHIC_PRINT -> 2
            FrameMaterial.ANALOG_FILM -> 3
        }

        GLES30.glUniform3f(uBgColor, bgR, bgG, bgB)
        GLES30.glUniform3f(uGlassTint, glassR, glassG, glassB)
        GLES30.glUniform1i(uMaterial, materialInt)
        GLES30.glUniform1f(uFrameThick, if (s.frameMaterial == FrameMaterial.FRAMELESS) 0f else s.frameThickness)
        GLES30.glUniform1f(uCornerRadius, s.cornerRadius)
        GLES30.glUniform1f(uReflection, s.glassReflectionIntensity)
        GLES30.glUniform1f(uEdgeHighlight, s.edgeHighlightIntensity)
        GLES30.glUniform1f(uBrightness, s.photoBrightness)
        GLES30.glUniform2f(uGyro, gyroController.offsetX, gyroController.offsetY)

        val currentSelected = selectedIds
        val searchFilter = searchMatchingIds
        val focusId = camera.focusedItemId
        val focusProgress = camera.focusProgress

        for (item in visible) {
            val dz = max(0.2f, camera.z - item.worldZ)
            val targetLod = computeDesiredLod(dz, item.id == focusId, s.qualityPreset)
            val entry = gpuTextures[item.id]
            if (entry == null || entry.lod < targetLod) {
                val cached = thumbnailPipeline.getCached(item.id, targetLod)
                if (cached != null) {
                    pendingUploads.add(PendingUpload(item.id, targetLod, cached))
                } else {
                    thumbnailPipeline.requestDecode(item, targetLod) { id, lod, bmp ->
                        pendingUploads.add(PendingUpload(id, lod, bmp))
                    }
                }
            }

            camera.computeItemModelMatrix(item, s, modelMatrix)
            Matrix.multiplyMM(mvpMatrix, 0, camera.viewProjectionMatrix, 0, modelMatrix, 0)
            GLES30.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)

            val texEntry = gpuTextures[item.id]
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texEntry?.texId ?: placeholderTexId)
            GLES30.glUniform1i(uTex, 0)
            GLES30.glUniform1f(uHasTex, if (texEntry != null) 1f else 0f)

            val dom = item.dominantColorArgb
            GLES30.glUniform3f(uDomColor, Color.red(dom) / 255f, Color.green(dom) / 255f, Color.blue(dom) / 255f)

            // Distance fog & focus recession
            val maxDist = (26f * s.spatialDepthScale).coerceAtLeast(12f)
            val normDist = ((dz - 1.5f) / maxDist).coerceIn(0f, 1f)
            val baseFog = normDist * normDist * s.depthFogIntensity * s.distanceFading
            val isFocused = item.id == focusId
            val fogAmount = if (isFocused) {
                baseFog * (1f - focusProgress)
            } else if (focusProgress > 0.01f) {
                (baseFog + focusProgress * 0.72f).coerceIn(0f, 0.96f)
            } else {
                baseFog.coerceIn(0f, 0.92f)
            }

            val dofDist = ((dz - 6.8f) / max(8f, maxDist * 0.65f)).coerceIn(0f, 1f)
            val dofSoftness = if (s.depthOfFieldEnabled && s.qualityPreset != QualityPreset.BATTERY_SAVER) {
                if (isFocused) 0f else (dofDist * 0.92f + focusProgress * 0.72f).coerceIn(0f, 1f)
            } else {
                0f
            }

            val searchDim = if (searchFilter != null && !searchFilter.contains(item.id)) 0.22f else 1f
            val focusFade = if (!isFocused && focusProgress > 0.01f) (1f - focusProgress * 0.85f) else 1f
            val finalAlpha = (albumTransitionFade * searchDim * focusFade).coerceIn(0.02f, 1f)

            GLES30.glUniform1f(uFogAmount, fogAmount)
            GLES30.glUniform1f(uSoftness, dofSoftness)
            GLES30.glUniform1f(uFadeAlpha, finalAlpha)
            GLES30.glUniform1f(uIsVideo, if (item.mediaType == MediaType.VIDEO) 1f else 0f)
            GLES30.glUniform1f(uIsSelected, if (currentSelected.contains(item.id)) 1f else 0f)
            GLES30.glUniform1f(uAspect, item.worldWidth / max(0.01f, item.worldHeight))

            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        }

        GLES30.glBindVertexArray(0)
    }

    private fun computeDesiredLod(distance: Float, isFocused: Boolean, preset: QualityPreset): Int {
        if (isFocused) return 2
        val base = when {
            distance < 4.5f -> 2
            distance < 11.5f -> 1
            else -> 0
        }
        return (base + preset.textureLodBoost).coerceIn(0, 2)
    }

    private fun initQuadGeometry() {
        // Position (x, y, z) + TexCoord (u, v) — Note v=0 is top of Android bitmap
        val planeVertices = floatArrayOf(
            -0.5f, -0.5f, 0f, 0f, 1f,
             0.5f, -0.5f, 0f, 1f, 1f,
            -0.5f,  0.5f, 0f, 0f, 0f,
             0.5f,  0.5f, 0f, 1f, 0f
        )
        val vaos = IntArray(2)
        val vbos = IntArray(2)
        GLES30.glGenVertexArrays(2, vaos, 0)
        GLES30.glGenBuffers(2, vbos, 0)

        quadVao = vaos[0]
        quadVbo = vbos[0]
        GLES30.glBindVertexArray(quadVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        val pb = toFloatBuffer(planeVertices)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, planeVertices.size * 4, pb, GLES30.GL_STATIC_DRAW)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 5 * 4, 0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 5 * 4, 3 * 4)
        GLES30.glEnableVertexAttribArray(1)

        val bgVertices = floatArrayOf(
            -1f, -1f, 0f, 0f,
             1f, -1f, 1f, 0f,
            -1f,  1f, 0f, 1f,
             1f,  1f, 1f, 1f
        )
        bgQuadVao = vaos[1]
        bgQuadVbo = vbos[1]
        GLES30.glBindVertexArray(bgQuadVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, bgQuadVbo)
        val bb = toFloatBuffer(bgVertices)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, bgVertices.size * 4, bb, GLES30.GL_STATIC_DRAW)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 4 * 4, 0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 4 * 4, 2 * 4)
        GLES30.glEnableVertexAttribArray(1)

        GLES30.glBindVertexArray(0)
    }

    private fun uploadBitmapTexture(bitmap: Bitmap, recycleTexId: Int): Int {
        val texId = if (recycleTexId != 0) recycleTexId else {
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            ids[0]
        }
        if (texId == 0) return 0
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        return texId
    }

    private fun createPlaceholderTexture(): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        val px = ByteBuffer.allocateDirect(4).put(byteArrayOf(30, 32, 40, -1)).apply { flip() }
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, 1, 1, 0,
            GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, px
        )
        return ids[0]
    }

    private fun buildProgram(vsSource: String, fsSource: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsSource)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsSource)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            android.util.Log.e("VoidRenderer", "Program link error: ${GLES30.glGetProgramInfoLog(prog)}")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            android.util.Log.e("VoidRenderer", "Shader compile error ($type): ${GLES30.glGetShaderInfoLog(shader)}")
        }
        return shader
    }

    private fun toFloatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(data)
                position(0)
            }

    companion object {
        private const val MAX_GPU_TEXTURES = 136

        private const val BG_VERTEX_SHADER = """#version 300 es
            layout(location = 0) in vec2 aPos;
            layout(location = 1) in vec2 aUv;
            out vec2 vUv;
            void main() {
                vUv = aUv;
                gl_Position = vec4(aPos, 0.9999, 1.0);
            }
        """

        private const val BG_FRAGMENT_SHADER = """#version 300 es
            precision highp float;
            in vec2 vUv;
            out vec4 fragColor;

            uniform vec3 uBgColor;
            uniform vec3 uGlowColor;
            uniform float uGlowIntensity;
            uniform float uDiffusion;
            uniform float uVignette;
            uniform vec2 uGyroOffset;
            uniform float uAspect;

            void main() {
                vec2 center = vec2(0.5 - uGyroOffset.x * 0.08, 0.49 + uGyroOffset.y * 0.08);
                vec2 delta = vUv - center;
                delta.x *= uAspect;
                float distSq = dot(delta, delta);
                float spread = mix(0.24, 1.15, uDiffusion);
                float glow = exp(-distSq / max(0.01, spread * spread)) * uGlowIntensity;

                vec2 edgeDelta = (vUv - 0.5) * vec2(uAspect, 1.0);
                float vig = smoothstep(0.32, 1.12, length(edgeDelta)) * uVignette * 0.62;

                vec3 col = mix(uBgColor, uGlowColor, clamp(glow, 0.0, 0.58));
                col *= (1.0 - vig);
                fragColor = vec4(col, 1.0);
            }
        """

        private const val PLANE_VERTEX_SHADER = """#version 300 es
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec2 aUv;
            uniform mat4 uMvpMatrix;
            out vec2 vUv;
            void main() {
                vUv = aUv;
                gl_Position = uMvpMatrix * vec4(aPos, 1.0);
            }
        """

        private const val PLANE_FRAGMENT_SHADER = """#version 300 es
            precision highp float;
            in vec2 vUv;
            out vec4 fragColor;

            uniform sampler2D uTexture;
            uniform float uHasTexture;
            uniform vec3 uDominantColor;
            uniform vec3 uBgColor;
            uniform vec3 uGlassTint;
            uniform int uMaterialType;
            uniform float uFrameThickness;
            uniform float uCornerRadius;
            uniform float uReflectionIntensity;
            uniform float uEdgeHighlight;
            uniform float uBrightness;
            uniform float uFogAmount;
            uniform float uDofSoftness;
            uniform float uFadeAlpha;
            uniform float uIsVideo;
            uniform float uIsSelected;
            uniform float uPlaneAspect;
            uniform vec2 uGyroOffset;

            float sdRoundedBox(vec2 p, vec2 b, float r) {
                vec2 q = abs(p) - b + r;
                return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
            }

            float sdTriangle(vec2 p, vec2 p0, vec2 p1, vec2 p2) {
                vec2 e0 = p1 - p0, e1 = p2 - p1, e2 = p0 - p2;
                vec2 v0 = p - p0, v1 = p - p1, v2 = p - p2;
                vec2 pq0 = v0 - e0 * clamp(dot(v0, e0) / dot(e0, e0), 0.0, 1.0);
                vec2 pq1 = v1 - e1 * clamp(dot(v1, e1) / dot(e1, e1), 0.0, 1.0);
                vec2 pq2 = v2 - e2 * clamp(dot(v2, e2) / dot(e2, e2), 0.0, 1.0);
                float s = sign(e0.x * e2.y - e0.y * e2.x);
                vec2 d = min(min(vec2(dot(pq0, pq0), s * (v0.x * e0.y - v0.y * e0.x)),
                                 vec2(dot(pq1, pq1), s * (v1.x * e1.y - v1.y * e1.x))),
                                 vec2(dot(pq2, pq2), s * (v2.x * e2.y - v2.y * e2.x)));
                return -sqrt(d.x) * sign(d.y);
            }

            void main() {
                vec2 aspectScale = vec2(max(uPlaneAspect, 1.0), max(1.0 / uPlaneAspect, 1.0));
                vec2 p = (vUv - 0.5) * aspectScale;
                vec2 halfOuter = 0.5 * aspectScale;
                float maxR = min(halfOuter.x, halfOuter.y) * 0.20;
                float rOuter = uCornerRadius * maxR;

                float dOuter = sdRoundedBox(p, halfOuter, rOuter);
                if (dOuter > 0.004) {
                    discard;
                }

                float borderSize = 0.0;
                if (uMaterialType == 0) borderSize = 0.016 * uFrameThickness;
                else if (uMaterialType == 2) borderSize = 0.042 * uFrameThickness;
                else if (uMaterialType == 3) borderSize = 0.055 * uFrameThickness;

                vec2 halfInner = max(halfOuter - vec2(borderSize), vec2(0.05));
                float rInner = max(0.0, rOuter - borderSize * 0.72);
                float dInner = sdRoundedBox(p, halfInner, rInner);

                // Map UV cleanly into inner photo rectangle
                vec2 photoUv = clamp(((p / halfInner) * 0.5) + 0.5, 0.001, 0.999);
                vec3 texColor = uDominantColor * 0.65;
                if (uHasTexture > 0.5) {
                    if (uDofSoftness > 0.06) {
                        float r1 = 0.0065 * uDofSoftness;
                        float r2 = r1 * 0.7071;
                        vec3 acc = texture(uTexture, photoUv).rgb * 0.22;
                        acc += texture(uTexture, clamp(photoUv + vec2(r1, 0.0), 0.001, 0.999)).rgb * 0.11;
                        acc += texture(uTexture, clamp(photoUv - vec2(r1, 0.0), 0.001, 0.999)).rgb * 0.11;
                        acc += texture(uTexture, clamp(photoUv + vec2(0.0, r1), 0.001, 0.999)).rgb * 0.11;
                        acc += texture(uTexture, clamp(photoUv - vec2(0.0, r1), 0.001, 0.999)).rgb * 0.11;
                        acc += texture(uTexture, clamp(photoUv + vec2(r2, r2), 0.001, 0.999)).rgb * 0.085;
                        acc += texture(uTexture, clamp(photoUv + vec2(-r2, r2), 0.001, 0.999)).rgb * 0.085;
                        acc += texture(uTexture, clamp(photoUv + vec2(r2, -r2), 0.001, 0.999)).rgb * 0.085;
                        acc += texture(uTexture, clamp(photoUv + vec2(-r2, -r2), 0.001, 0.999)).rgb * 0.085;
                        texColor = acc;
                    } else {
                        texColor = texture(uTexture, photoUv).rgb;
                    }
                }
                texColor *= uBrightness;

                vec3 surfaceColor = texColor;

                // Directional optical geometry lighting for Spatial Glass
                vec2 normPos = p / max(halfOuter, vec2(0.01));
                float normLen = max(length(normPos), 0.001);
                vec2 bevelDir = normPos / normLen;
                vec2 lightPrimary = normalize(vec2(0.42 + uGyroOffset.x * 0.55, 0.88 - uGyroOffset.y * 0.55));
                vec2 lightBounce = normalize(vec2(-0.48, -0.78));
                float topLight = pow(max(dot(bevelDir, lightPrimary), 0.0001), 1.6);
                float bounceLight = pow(max(dot(bevelDir, lightBounce), 0.0001), 2.4) * 0.45;
                float cornerCatch = pow(clamp(abs(bevelDir.x * bevelDir.y) * 2.0, 0.0001, 1.0), 1.4) * 0.55;

                // Subtle diagonal optical glass sheen across plane for Material 0
                if (uMaterialType == 0) {
                    float lightBand = dot(vUv - 0.5, normalize(vec2(0.62 + uGyroOffset.x * 0.45, -0.78 + uGyroOffset.y * 0.45)));
                    float spec = exp(-pow(lightBand - 0.15, 2.0) * 14.0) * 0.13 * uReflectionIntensity;
                    float upperWash = smoothstep(-0.3, 0.65, -p.y / max(halfOuter.y, 0.1)) * 0.045 * uReflectionIntensity;
                    surfaceColor += uGlassTint * (spec + upperWash);
                }

                // Frame material border styling
                if (dInner > 0.0) {
                    if (uMaterialType == 0) {
                        // Spatial Glass translucent beveled rim
                        float edgeFactor = smoothstep(0.0, max(borderSize, 0.001), dInner);
                        vec3 frostedTint = mix(texColor * 1.10, uGlassTint * 0.52, 0.46 + edgeFactor * 0.28);
                        float bevelSpec = (0.28 + topLight * 0.92 + cornerCatch * 0.65 + bounceLight) * uEdgeHighlight;
                        surfaceColor = frostedTint + uGlassTint * bevelSpec * 0.62;
                    } else if (uMaterialType == 2) {
                        // Photographic Print warm archival matte paper
                        float grain = fract(sin(dot(vUv * 120.0, vec2(12.9898, 78.233))) * 43758.5453) * 0.03;
                        surfaceColor = vec3(0.91 - grain, 0.895 - grain, 0.865 - grain);
                    } else if (uMaterialType == 3) {
                        // Analog Film rebate + sprocket ticks
                        surfaceColor = vec3(0.065, 0.062, 0.068);
                        if (abs(p.x) > (halfOuter.x - borderSize * 0.78)) {
                            float notch = fract((vUv.y * 9.0));
                            if (notch > 0.28 && notch < 0.72) {
                                surfaceColor = mix(surfaceColor, uBgColor, 0.7);
                            }
                        }
                    }
                }

                // Luminous optical edge catchlight for Spatial Glass
                if (uMaterialType == 0 && uEdgeHighlight > 0.01) {
                    float hairline = exp(-abs(dOuter) * 310.0) * (0.34 + topLight * 0.86 + cornerCatch * 0.45 + bounceLight) * uEdgeHighlight * 0.66;
                    surfaceColor += uGlassTint * hairline;
                }

                // Minimal SDF Play icon in bottom-right corner for videos
                if (uIsVideo > 0.5 && dInner < -0.02) {
                    vec2 badgeCenter = vec2(halfInner.x - 0.095, halfInner.y - 0.095);
                    vec2 bp = p - badgeCenter;
                    float circleDist = length(bp) - 0.055;
                    if (circleDist < 0.003) {
                        float circleAlpha = 1.0 - smoothstep(-0.003, 0.003, circleDist);
                        surfaceColor = mix(surfaceColor, vec3(0.04, 0.04, 0.06), circleAlpha * 0.58);
                        float ring = exp(-abs(circleDist) * 260.0) * 0.45;
                        surfaceColor += vec3(0.92, 0.94, 1.0) * ring;
                        float triDist = sdTriangle(bp, vec2(-0.016, -0.022), vec2(-0.016, 0.022), vec2(0.026, 0.0));
                        float triAlpha = 1.0 - smoothstep(-0.002, 0.002, triDist);
                        surfaceColor = mix(surfaceColor, vec3(0.95, 0.96, 1.0), triAlpha * 0.92);
                    }
                }

                // Multi-selection subtle optical highlight outline
                if (uIsSelected > 0.5) {
                    float selBand = smoothstep(-0.024, -0.004, dOuter);
                    surfaceColor = mix(surfaceColor, vec3(0.88, 0.92, 1.0), selBand * 0.85);
                }

                // Atmospheric distance attenuation toward void background
                surfaceColor = mix(surfaceColor, uBgColor, clamp(uFogAmount, 0.0, 0.96));

                // Anti-aliased outer perimeter alpha, keeping interior strictly opaque (alpha = 1.0 * fade)
                float edgeAA = 1.0 - smoothstep(-0.003, 0.003, dOuter);
                fragColor = vec4(surfaceColor, edgeAA * uFadeAlpha);
            }
        """
    }
}
