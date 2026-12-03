package com.example.spatial

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import com.example.model.SpatialMediaItem
import com.example.model.VoidSettings

/**
 * Lifecycle-aware OpenGL ES 3.0 GLSurfaceView integrating touch gestures
 * (pan, fling, pinch-to-travel, depth-aware tap, long-press) with SpatialCamera.
 */
@SuppressLint("ViewConstructor")
class VoidGLSurfaceView(
    context: Context,
    private val camera: SpatialCamera,
    private val renderer: VoidRenderer,
    private val getSettings: () -> VoidSettings,
    private val onTapMemory: (SpatialMediaItem?) -> Unit,
    private val onLongPressMemory: (SpatialMediaItem) -> Unit
) : GLSurfaceView(context) {

    private var isScaling = false

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                isScaling = true
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                camera.onPinchZoom(detector.scaleFactor, getSettings())
                requestRender()
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                isScaling = false
            }
        }
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float
            ): Boolean {
                if (!isScaling) {
                    camera.onPan(-distanceX, -distanceY, getSettings())
                    requestRender()
                }
                return true
            }

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (!isScaling) {
                    camera.onFling(velocityX, velocityY, getSettings())
                    requestRender()
                }
                return true
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                val hit = camera.raycastHitTest(
                    screenX = e.x,
                    screenY = e.y,
                    candidates = renderer.visibleItemsSnapshot,
                    settings = getSettings()
                )
                onTapMemory(hit)
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                val hit = camera.raycastHitTest(
                    screenX = e.x,
                    screenY = e.y,
                    candidates = renderer.visibleItemsSnapshot,
                    settings = getSettings()
                )
                if (hit != null) {
                    onLongPressMemory(hit)
                }
            }
        }
    )

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (camera.focusPhase != FocusPhase.IDLE) return false
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)
        return true
    }

    fun updateRenderMode(settings: VoidSettings, isSettledFocused: Boolean) {
        val desired = if (isSettledFocused) {
            RENDERMODE_WHEN_DIRTY
        } else {
            RENDERMODE_CONTINUOUSLY
        }
        if (renderMode != desired) {
            renderMode = desired
        }
    }
}
