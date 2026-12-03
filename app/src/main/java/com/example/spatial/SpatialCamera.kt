package com.example.spatial

import android.opengl.Matrix
import com.example.model.SpatialMediaItem
import com.example.model.VoidSettings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.tan

enum class FocusPhase {
    IDLE,
    APPROACHING,
    FOCUSED,
    RETURNING
}

/**
 * True world-space 3D virtual camera controller with perspective projection, inertial motion,
 * smooth memory approach/return transitions, and ray-casting hit testing.
 */
class SpatialCamera {

    var x: Float = 0f
    var y: Float = 0f
    var z: Float = 1.6f

    private var vx: Float = 0f
    private var vy: Float = 0f
    private var vz: Float = 0f

    // Saved pre-focus position so returning restores the user's exact location in the void
    private var savedX: Float = 0f
    private var savedY: Float = 0f
    private var savedZ: Float = 1.6f

    // Smooth programmatic travel target (e.g., Recenter, Search Travel, Cluster Travel)
    private var travelActive = false
    private var travelTargetX = 0f
    private var travelTargetY = 0f
    private var travelTargetZ = 1.6f

    // Focus transition state
    var focusPhase: FocusPhase = FocusPhase.IDLE
        private set
    var focusedItemId: String? = null
        private set
    var focusProgress: Float = 0f
        private set

    private var focusStartX = 0f
    private var focusStartY = 0f
    private var focusStartZ = 1.6f
    private var focusTargetX = 0f
    private var focusTargetY = 0f
    private var focusTargetZ = 0f

    // Reusable matrices
    val viewMatrix = FloatArray(16)
    val projectionMatrix = FloatArray(16)
    val viewProjectionMatrix = FloatArray(16)
    private val invViewProjectionMatrix = FloatArray(16)
    private val tempModelMatrix = FloatArray(16)
    private val tempInvModelMatrix = FloatArray(16)

    var viewportWidth: Int = 1
        private set
    var viewportHeight: Int = 1
        private set

    @Volatile
    var elapsedTimeSec: Float = 0f
        private set

    var onFocusSettled: ((String) -> Unit)? = null
    var onFocusReturned: (() -> Unit)? = null

    fun setViewport(width: Int, height: Int, settings: VoidSettings) {
        viewportWidth = max(1, width)
        viewportHeight = max(1, height)
        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        val fov = (settings.cameraFovDeg / settings.perspectiveStrength.coerceIn(0.6f, 1.4f))
            .coerceIn(32f, 82f)
        Matrix.perspectiveM(projectionMatrix, 0, fov, aspect, 0.1f, 120f)
    }

    fun restorePosition(cx: Float, cy: Float, cz: Float) {
        x = cx
        y = cy
        z = cz.coerceIn(MIN_CAM_Z, MAX_CAM_Z)
        vx = 0f
        vy = 0f
        vz = 0f
        travelActive = false
    }

    fun onPan(dxPixels: Float, dyPixels: Float, settings: VoidSettings) {
        if (focusPhase != FocusPhase.IDLE) return
        travelActive = false
        val speedScale = settings.cameraSpeed * settings.touchParallaxIntensity
        val depthScale = max(1.8f, abs(z - (-6f))) * 0.0022f
        val dxWorld = -dxPixels * depthScale * speedScale
        val dyWorld = dyPixels * depthScale * speedScale
        x = (x + dxWorld).coerceIn(-MAX_LATERAL, MAX_LATERAL)
        y = (y + dyWorld).coerceIn(-MAX_LATERAL, MAX_LATERAL)
        vx = dxWorld * 22f
        vy = dyWorld * 22f
    }

    fun onPinchZoom(scaleFactor: Float, settings: VoidSettings) {
        if (focusPhase != FocusPhase.IDLE) return
        travelActive = false
        val delta = (scaleFactor - 1f) * 7.5f * settings.zoomSensitivity
        z = (z - delta).coerceIn(MIN_CAM_Z, MAX_CAM_Z)
        vz = -delta * 10f
    }

    fun onFling(velocityXPx: Float, velocityYPx: Float, settings: VoidSettings) {
        if (focusPhase != FocusPhase.IDLE || settings.reducedMotion) return
        val speedScale = settings.cameraSpeed * settings.touchParallaxIntensity
        val depthScale = max(1.8f, abs(z - (-6f))) * 0.0014f
        vx = (-velocityXPx * depthScale * speedScale).coerceIn(-18f, 18f)
        vy = (velocityYPx * depthScale * speedScale).coerceIn(-18f, 18f)
    }

    fun recenter(reducedMotion: Boolean) {
        if (focusPhase != FocusPhase.IDLE) return
        travelTo(0f, 0f, 1.6f, reducedMotion)
    }

    fun travelTo(tx: Float, ty: Float, tz: Float, reducedMotion: Boolean) {
        if (focusPhase != FocusPhase.IDLE) return
        vx = 0f
        vy = 0f
        vz = 0f
        if (reducedMotion) {
            x = tx.coerceIn(-MAX_LATERAL, MAX_LATERAL)
            y = ty.coerceIn(-MAX_LATERAL, MAX_LATERAL)
            z = tz.coerceIn(MIN_CAM_Z, MAX_CAM_Z)
            travelActive = false
        } else {
            travelTargetX = tx.coerceIn(-MAX_LATERAL, MAX_LATERAL)
            travelTargetY = ty.coerceIn(-MAX_LATERAL, MAX_LATERAL)
            travelTargetZ = tz.coerceIn(MIN_CAM_Z, MAX_CAM_Z)
            travelActive = true
        }
    }

    fun beginFocus(item: SpatialMediaItem, settings: VoidSettings) {
        savedX = x
        savedY = y
        savedZ = z
        vx = 0f
        vy = 0f
        vz = 0f
        travelActive = false

        focusedItemId = item.id
        focusStartX = x
        focusStartY = y
        focusStartZ = z

        // Compute ideal distance so the oriented plane fills the viewport cleanly
        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        val fovRad = Math.toRadians(
            (settings.cameraFovDeg / settings.perspectiveStrength.coerceIn(0.6f, 1.4f))
                .coerceIn(32f, 82f).toDouble()
        ).toFloat()
        val halfTanY = tan(fovRad * 0.5f)
        val halfTanX = halfTanY * aspect
        val distForHeight = (item.worldHeight * 0.5f) / (halfTanY * 0.86f)
        val distForWidth = (item.worldWidth * 0.5f) / (halfTanX * 0.90f)
        val approachDist = max(distForHeight, distForWidth).coerceIn(1.15f, 6.0f)

        focusTargetX = item.worldX
        focusTargetY = item.worldY
        focusTargetZ = item.worldZ + approachDist

        if (settings.reducedMotion) {
            x = focusTargetX
            y = focusTargetY
            z = focusTargetZ
            focusProgress = 1f
            focusPhase = FocusPhase.FOCUSED
            onFocusSettled?.invoke(item.id)
        } else {
            focusProgress = 0f
            focusPhase = FocusPhase.APPROACHING
        }
    }

    fun switchFocusedTarget(item: SpatialMediaItem, settings: VoidSettings) {
        focusedItemId = item.id
        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        val fovRad = Math.toRadians(
            (settings.cameraFovDeg / settings.perspectiveStrength.coerceIn(0.6f, 1.4f))
                .coerceIn(32f, 82f).toDouble()
        ).toFloat()
        val halfTanY = tan(fovRad * 0.5f)
        val halfTanX = halfTanY * aspect
        val distForHeight = (item.worldHeight * 0.5f) / (halfTanY * 0.86f)
        val distForWidth = (item.worldWidth * 0.5f) / (halfTanX * 0.90f)
        val approachDist = max(distForHeight, distForWidth).coerceIn(1.15f, 6.0f)
        x = item.worldX
        y = item.worldY
        z = item.worldZ + approachDist
        focusTargetX = x
        focusTargetY = y
        focusTargetZ = z
        focusProgress = 1f
        focusPhase = FocusPhase.FOCUSED
    }

    fun beginReturnFromFocus(reducedMotion: Boolean) {
        if (focusPhase == FocusPhase.IDLE) return
        if (reducedMotion) {
            x = savedX
            y = savedY
            z = savedZ
            focusProgress = 0f
            focusPhase = FocusPhase.IDLE
            focusedItemId = null
            onFocusReturned?.invoke()
        } else {
            focusPhase = FocusPhase.RETURNING
        }
    }

    fun isMovedFromHome(): Boolean =
        abs(x) > 0.6f || abs(y) > 0.6f || abs(z - 1.6f) > 0.9f

    fun isOverviewZoom(): Boolean = z > 7.5f

    fun step(dtSec: Float, settings: VoidSettings, gyroX: Float, gyroY: Float) {
        val dt = dtSec.coerceIn(0.001f, 0.05f)
        if (settings.ambientFloatingEnabled && !settings.reducedMotion) {
            elapsedTimeSec += dt * (0.4f + settings.ambientFloatingSpeed * 0.9f)
        }

        val transitionSec = (settings.transitionDurationMs / 1000f).coerceIn(0.18f, 0.95f)

        when (focusPhase) {
            FocusPhase.APPROACHING -> {
                focusProgress = (focusProgress + dt / transitionSec).coerceAtMost(1f)
                val eased = easeOutCubic(focusProgress)
                x = lerp(focusStartX, focusTargetX, eased)
                y = lerp(focusStartY, focusTargetY, eased)
                z = lerp(focusStartZ, focusTargetZ, eased)
                if (focusProgress >= 1f) {
                    focusPhase = FocusPhase.FOCUSED
                    focusedItemId?.let { onFocusSettled?.invoke(it) }
                }
            }

            FocusPhase.RETURNING -> {
                focusProgress = (focusProgress - dt / transitionSec).coerceAtLeast(0f)
                val eased = easeOutCubic(focusProgress)
                x = lerp(savedX, focusTargetX, eased)
                y = lerp(savedY, focusTargetY, eased)
                z = lerp(savedZ, focusTargetZ, eased)
                if (focusProgress <= 0f) {
                    focusPhase = FocusPhase.IDLE
                    focusedItemId = null
                    onFocusReturned?.invoke()
                }
            }

            FocusPhase.FOCUSED -> {
                x = focusTargetX
                y = focusTargetY
                z = focusTargetZ
            }

            FocusPhase.IDLE -> {
                if (travelActive) {
                    val alpha = 1f - exp(-7.5f * dt)
                    x = lerp(x, travelTargetX, alpha)
                    y = lerp(y, travelTargetY, alpha)
                    z = lerp(z, travelTargetZ, alpha)
                    if (abs(x - travelTargetX) < 0.02f &&
                        abs(y - travelTargetY) < 0.02f &&
                        abs(z - travelTargetZ) < 0.02f
                    ) {
                        x = travelTargetX
                        y = travelTargetY
                        z = travelTargetZ
                        travelActive = false
                    }
                } else {
                    val damping = (1f - settings.cameraInertia.coerceIn(0.5f, 0.96f)) * 42f + 1.5f
                    val decay = exp(-damping * dt)
                    x = (x + vx * dt).coerceIn(-MAX_LATERAL, MAX_LATERAL)
                    y = (y + vy * dt).coerceIn(-MAX_LATERAL, MAX_LATERAL)
                    z = (z + vz * dt).coerceIn(MIN_CAM_Z, MAX_CAM_Z)
                    vx *= decay
                    vy *= decay
                    vz *= decay
                    if (abs(vx) < 0.005f) vx = 0f
                    if (abs(vy) < 0.005f) vy = 0f
                    if (abs(vz) < 0.005f) vz = 0f
                }
            }
        }

        // Apply bounded gyro parallax offset cleanly when not locked inside focused view
        val gyroFactor = if (settings.gyroEnabled && !settings.reducedMotion && focusPhase == FocusPhase.IDLE) {
            settings.gyroParallaxIntensity * 0.42f
        } else {
            0f
        }
        val eyeX = x + gyroX * gyroFactor
        val eyeY = y - gyroY * gyroFactor
        val lookX = x - gyroX * (gyroFactor * 0.35f)
        val lookY = y + gyroY * (gyroFactor * 0.35f)

        Matrix.setLookAtM(
            viewMatrix, 0,
            eyeX, eyeY, z,
            lookX, lookY, z - 6f,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(viewProjectionMatrix, 0, projectionMatrix, 0, viewMatrix, 0)
    }

    fun computeItemModelMatrix(
        item: SpatialMediaItem,
        settings: VoidSettings,
        outMatrix: FloatArray
    ) {
        val isFocusedItem = item.id == focusedItemId
        val floatAmp = if (settings.ambientFloatingEnabled && !settings.reducedMotion && !isFocusedItem) {
            settings.ambientFloatingIntensity * 0.09f
        } else if (isFocusedItem && focusPhase == FocusPhase.IDLE) {
            settings.ambientFloatingIntensity * 0.09f
        } else {
            0f
        }

        val t = elapsedTimeSec
        val phase = item.phaseOffset
        val floatX = sin(t * 0.65f + phase) * floatAmp
        val floatY = cos(t * 0.52f + phase * 1.37f) * floatAmp * 1.15f
        val floatZ = sin(t * 0.38f + phase * 0.71f) * floatAmp * 0.6f
        val floatRot = sin(t * 0.44f + phase) * 1.2f * (if (floatAmp > 0f) 1f else 0f)

        val alignFactor = if (isFocusedItem) (1f - easeOutCubic(focusProgress)) else 1f

        Matrix.setIdentityM(outMatrix, 0)
        Matrix.translateM(
            outMatrix, 0,
            item.worldX + floatX,
            item.worldY + floatY,
            item.worldZ + floatZ
        )
        Matrix.rotateM(outMatrix, 0, item.rotationDegY * alignFactor, 0f, 1f, 0f)
        Matrix.rotateM(outMatrix, 0, item.rotationDegX * alignFactor, 1f, 0f, 0f)
        Matrix.rotateM(outMatrix, 0, (item.rotationDegZ + floatRot) * alignFactor, 0f, 0f, 1f)
        Matrix.scaleM(outMatrix, 0, item.worldWidth, item.worldHeight, 1f)
    }

    /**
     * Exact ray-plane intersection against visible oriented planes in 3D space.
     * Returns the nearest visible item (smallest positive ray distance t) under screen touch (sx, sy).
     */
    fun raycastHitTest(
        screenX: Float,
        screenY: Float,
        candidates: List<SpatialMediaItem>,
        settings: VoidSettings
    ): SpatialMediaItem? {
        if (!Matrix.invertM(invViewProjectionMatrix, 0, viewProjectionMatrix, 0)) return null

        val ndcX = (2f * screenX / viewportWidth.toFloat()) - 1f
        val ndcY = 1f - (2f * screenY / viewportHeight.toFloat())

        val nearWorld = FloatArray(4)
        val farWorld = FloatArray(4)
        Matrix.multiplyMV(nearWorld, 0, invViewProjectionMatrix, 0, floatArrayOf(ndcX, ndcY, -1f, 1f), 0)
        Matrix.multiplyMV(farWorld, 0, invViewProjectionMatrix, 0, floatArrayOf(ndcX, ndcY, 1f, 1f), 0)

        if (abs(nearWorld[3]) < 1e-6f || abs(farWorld[3]) < 1e-6f) return null
        val ox = nearWorld[0] / nearWorld[3]
        val oy = nearWorld[1] / nearWorld[3]
        val oz = nearWorld[2] / nearWorld[3]

        val fx = farWorld[0] / farWorld[3]
        val fy = farWorld[1] / farWorld[3]
        val fz = farWorld[2] / farWorld[3]

        val dx = fx - ox
        val dy = fy - oy
        val dz = fz - oz

        var bestItem: SpatialMediaItem? = null
        var bestT = Float.MAX_VALUE

        val localOrigin = FloatArray(4)
        val localDir = FloatArray(4)

        for (item in candidates) {
            if (item.worldZ >= z - 0.15f) continue // Behind camera
            computeItemModelMatrix(item, settings, tempModelMatrix)
            if (!Matrix.invertM(tempInvModelMatrix, 0, tempModelMatrix, 0)) continue

            Matrix.multiplyMV(localOrigin, 0, tempInvModelMatrix, 0, floatArrayOf(ox, oy, oz, 1f), 0)
            Matrix.multiplyMV(localDir, 0, tempInvModelMatrix, 0, floatArrayOf(dx, dy, dz, 0f), 0)

            val ldz = localDir[2]
            if (abs(ldz) < 1e-6f) continue
            val t = -localOrigin[2] / ldz
            if (t <= 0f || t >= bestT) continue

            val hitX = localOrigin[0] + t * localDir[0]
            val hitY = localOrigin[1] + t * localDir[1]
            // Unit quad spans [-0.5, 0.5] in local X and Y
            if (abs(hitX) <= 0.52f && abs(hitY) <= 0.52f) {
                bestT = t
                bestItem = item
            }
        }

        return bestItem
    }

    private fun easeOutCubic(t: Float): Float {
        val inv = 1f - t.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    companion object {
        const val MIN_CAM_Z = -32f
        const val MAX_CAM_Z = 24f
        const val MAX_LATERAL = 48f
    }
}
