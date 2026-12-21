package com.example.viewer3d

import android.annotation.SuppressLint
import android.opengl.GLSurfaceView
import android.view.GestureDetector
import android.view.MotionEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.McStructureItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.hypot

enum class CameraPreset {
    ISO,
    FRONT,
    BACK,
    TOP,
    SIDE,
}

@SuppressLint("ClickableViewAccessibility")
@Composable
fun Structure3DViewer(
    structure: McStructureItem,
    showGrid: Boolean,
    cameraPresetTrigger: Pair<CameraPreset, Int>,
    texturePackVersion: Int = 0,
    autoRotate: Boolean = false,
    maxYInclusive: Int? = null,
    zoomCommandTrigger: Pair<Boolean, Int> = true to 0,
    onFirstInteract: () -> Unit = {},
    onUserCameraMove: () -> Unit = {},
    onDoubleTapReset: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isBuildingMesh by remember { mutableStateOf(true) }
    var meshData by remember { mutableStateOf<VoxelMeshBuilder.VoxelMeshData?>(null) }
    var lastStructureId by remember { mutableStateOf<String?>(null) }
    var lastTextureVersion by remember { mutableStateOf(texturePackVersion) }

    val latestOnFirstInteract by rememberUpdatedState(onFirstInteract)
    val latestOnUserCameraMove by rememberUpdatedState(onUserCameraMove)
    val latestOnDoubleTapReset by rememberUpdatedState(onDoubleTapReset)

    val renderer = remember { StructureGlRenderer() }
    val glSurfaceView = remember(context, renderer) {
        var lastSingleX = 0f
        var lastSingleY = 0f
        var downX = 0f
        var downY = 0f
        var userMovedReported = false
        var doubleTapTriggered = false
        var lastPinchDist = 0f
        var lastCenterX = 0f
        var lastCenterY = 0f

        lateinit var surfaceViewRef: GLSurfaceView
        val gestureDetector = GestureDetector(
            context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent): Boolean = true

                override fun onDoubleTap(e: MotionEvent): Boolean {
                    doubleTapTriggered = true
                    surfaceViewRef.queueEvent {
                        renderer.applyCameraPreset(CameraPreset.ISO)
                    }
                    latestOnDoubleTapReset()
                    return true
                }
            },
        )

        GLSurfaceView(context).apply {
            surfaceViewRef = this
            setEGLContextClientVersion(2)
            setEGLConfigChooser(8, 8, 8, 8, 16, 0)
            preserveEGLContextOnPause = true
            setRenderer(renderer)
            this.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY

            setOnTouchListener { v, event ->
                gestureDetector.onTouchEvent(event)
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                        latestOnFirstInteract()
                        renderer.isInteracting = true
                        lastSingleX = event.x
                        lastSingleY = event.y
                        downX = event.x
                        downY = event.y
                        userMovedReported = false
                        doubleTapTriggered = false
                        lastPinchDist = 0f
                    }
                    MotionEvent.ACTION_POINTER_DOWN -> {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                        renderer.isInteracting = true
                        if (event.pointerCount >= 2) {
                            val dx = event.getX(0) - event.getX(1)
                            val dy = event.getY(0) - event.getY(1)
                            lastPinchDist = hypot(dx, dy)
                            lastCenterX = (event.getX(0) + event.getX(1)) * 0.5f
                            lastCenterY = (event.getY(0) + event.getY(1)) * 0.5f
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (doubleTapTriggered) return@setOnTouchListener true
                        if (event.pointerCount == 1) {
                            val dx = event.x - lastSingleX
                            val dy = event.y - lastSingleY
                            lastSingleX = event.x
                            lastSingleY = event.y
                            if (!userMovedReported && hypot(event.x - downX, event.y - downY) > 6f) {
                                userMovedReported = true
                                latestOnUserCameraMove()
                            }
                            if (userMovedReported) {
                                queueEvent { renderer.orbitBy(dx, dy) }
                            }
                        } else if (event.pointerCount >= 2) {
                            val dx = event.getX(0) - event.getX(1)
                            val dy = event.getY(0) - event.getY(1)
                            val dist = hypot(dx, dy)
                            val cx = (event.getX(0) + event.getX(1)) * 0.5f
                            val cy = (event.getY(0) + event.getY(1)) * 0.5f
                            if (!userMovedReported) {
                                userMovedReported = true
                                latestOnUserCameraMove()
                            }
                            if (lastPinchDist > 5f && dist > 5f) {
                                val scale = dist / lastPinchDist
                                queueEvent { renderer.zoomBy(scale) }
                            }
                            if (lastPinchDist > 0f) {
                                val panDx = cx - lastCenterX
                                val panDy = cy - lastCenterY
                                queueEvent { renderer.panBy(panDx, panDy) }
                            }
                            lastPinchDist = dist
                            lastCenterX = cx
                            lastCenterY = cy
                        }
                    }
                    MotionEvent.ACTION_POINTER_UP -> {
                        if (event.pointerCount == 2) {
                            val remainingIdx = if (event.actionIndex == 0) 1 else 0
                            lastSingleX = event.getX(remainingIdx)
                            lastSingleY = event.getY(remainingIdx)
                            lastPinchDist = 0f
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                        renderer.isInteracting = false
                        doubleTapTriggered = false
                        lastPinchDist = 0f
                    }
                }
                true
            }
        }
    }

    DisposableEffect(lifecycleOwner, glSurfaceView) {
        var isDisposed = false
        var isPaused = false
        val observer = LifecycleEventObserver { _, event ->
            if (isDisposed) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (isPaused) {
                        glSurfaceView.onResume()
                        isPaused = false
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    if (!isPaused) {
                        glSurfaceView.onPause()
                        isPaused = true
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            isDisposed = true
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (!isPaused) {
                glSurfaceView.onPause()
                isPaused = true
            }
        }
    }

    val effectiveMaxY = (maxYInclusive ?: (structure.sizeY - 1)).coerceIn(0, (structure.sizeY - 1).coerceAtLeast(0))

    LaunchedEffect(structure.id, texturePackVersion, effectiveMaxY) {
        val isFullReload = lastStructureId != structure.id || lastTextureVersion != texturePackVersion || meshData == null
        if (isFullReload) {
            isBuildingMesh = true
        }
        val built = withContext(Dispatchers.Default) {
            VoxelMeshBuilder.buildMesh(structure.voxelGrid, maxYInclusive = effectiveMaxY)
        }
        meshData = built
        lastTextureVersion = texturePackVersion
        isBuildingMesh = false
    }

    LaunchedEffect(meshData) {
        val data = meshData ?: return@LaunchedEffect
        val resetCam = lastStructureId != structure.id
        lastStructureId = structure.id
        renderer.submitMesh(data, resetCam)
    }

    LaunchedEffect(showGrid) {
        renderer.showGrid = showGrid
    }

    LaunchedEffect(autoRotate) {
        renderer.autoRotate = autoRotate
    }

    LaunchedEffect(cameraPresetTrigger) {
        if (cameraPresetTrigger.second > 0) {
            glSurfaceView.queueEvent {
                renderer.applyCameraPreset(cameraPresetTrigger.first)
            }
        }
    }

    LaunchedEffect(zoomCommandTrigger) {
        if (zoomCommandTrigger.second > 0) {
            glSurfaceView.queueEvent {
                renderer.zoomStep(zoomCommandTrigger.first)
            }
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { glSurfaceView },
            onRelease = { view -> view.onPause() },
            modifier = Modifier.fillMaxSize(),
        )
        if (isBuildingMesh) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
