package com.example.viewer3d

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

class StructureGlRenderer : GLSurfaceView.Renderer {

    private class GpuChunk(
        val vboId: Int,
        val iboId: Int,
        val indexCount: Int,
        val lineIboId: Int,
        val lineIndexCount: Int,
    )

    private var voxelProgram = 0
    private var lineProgram = 0
    private var outlineProgram = 0

    private var vMvpHandle = -1
    private var vAtlasHandle = -1
    private var vTilesPerRowHandle = -1
    private var vRenderModeHandle = -1
    private var vPosHandle = -1
    private var vNormHandle = -1
    private var vUvHandle = -1
    private var vColorHandle = -1
    private var vStyleHandle = -1
    private var vSpanHandle = -1

    private var lMvpHandle = -1
    private var lPosHandle = -1
    private var lColorHandle = -1

    private var oMvpHandle = -1
    private var oPosHandle = -1
    private var oColorHandle = -1

    private var maxLineWidth = 2.0f
    private var maxTextureSize = 2048

    private val opaqueGpuChunks = ArrayList<GpuChunk>()
    private val transGpuChunks = ArrayList<GpuChunk>()
    private var gridVboId = 0
    private var gridVertexCount = 0
    private var atlasTexId = 0
    private var atlasTilesPerRow = 1f

    private var pendingMesh: Pair<VoxelMeshBuilder.VoxelMeshData, Boolean>? = null
    private var lastUploadedMesh: VoxelMeshBuilder.VoxelMeshData? = null
    private val meshLock = Any()

    private var yaw = 0.78f
    private var pitch = 0.46f
    private var distance = 26f
    private var defaultDistance = 26f
    private var targetX = 0f
    private var targetY = 0f
    private var targetZ = 0f
    private var defaultTargetX = 0f
    private var defaultTargetY = 0f
    private var defaultTargetZ = 0f
    private var structureSizeX = 16f
    private var structureSizeY = 16f
    private var structureSizeZ = 16f
    private var modelSpan = 16f

    private var hasPresetAnim = false
    private var animYaw = 0.78f
    private var animPitch = 0.46f
    private var animDistance = 26f
    private var animTargetX = 0f
    private var animTargetY = 0f
    private var animTargetZ = 0f
    private var lastFrameTimeNs = 0L

    private var velYaw = 0f
    private var velPitch = 0f
    @Volatile var showGrid = true
    @Volatile var autoRotate = false
    @Volatile var isInteracting = false

    private var viewportWidth = 1
    private var viewportHeight = 1
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // EGL context may have been recreated: discard stale GPU IDs without calling glDelete*.
        opaqueGpuChunks.clear()
        transGpuChunks.clear()
        gridVboId = 0
        gridVertexCount = 0
        atlasTexId = 0
        atlasTilesPerRow = 1f

        synchronized(meshLock) {
            if (pendingMesh == null && lastUploadedMesh != null) {
                pendingMesh = lastUploadedMesh!! to false
            }
        }

        GLES20.glClearColor(0.063f, 0.090f, 0.149f, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        val lineWidthRange = FloatArray(2)
        GLES20.glGetFloatv(GLES20.GL_ALIASED_LINE_WIDTH_RANGE, lineWidthRange, 0)
        maxLineWidth = max(1.0f, lineWidthRange[1])

        val maxTexArr = IntArray(1)
        GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxTexArr, 0)
        maxTextureSize = if (maxTexArr[0] > 0) maxTexArr[0] else 2048

        voxelProgram = createProgram(VOXEL_VS, VOXEL_FS)
        if (voxelProgram > 0) {
            vMvpHandle = GLES20.glGetUniformLocation(voxelProgram, "uMvp")
            vAtlasHandle = GLES20.glGetUniformLocation(voxelProgram, "uAtlasTex")
            vTilesPerRowHandle = GLES20.glGetUniformLocation(voxelProgram, "uTilesPerRow")
            vRenderModeHandle = GLES20.glGetUniformLocation(voxelProgram, "uRenderMode")
            vPosHandle = GLES20.glGetAttribLocation(voxelProgram, "aPos")
            vNormHandle = GLES20.glGetAttribLocation(voxelProgram, "aNormal")
            vUvHandle = GLES20.glGetAttribLocation(voxelProgram, "aUv")
            vColorHandle = GLES20.glGetAttribLocation(voxelProgram, "aColor")
            vStyleHandle = GLES20.glGetAttribLocation(voxelProgram, "aStyle")
            vSpanHandle = GLES20.glGetAttribLocation(voxelProgram, "aFaceSpan")
        } else {
            vMvpHandle = -1; vAtlasHandle = -1; vTilesPerRowHandle = -1; vRenderModeHandle = -1
            vPosHandle = -1; vNormHandle = -1; vUvHandle = -1; vColorHandle = -1
            vStyleHandle = -1; vSpanHandle = -1
        }

        lineProgram = createProgram(LINE_VS, LINE_FS)
        if (lineProgram > 0) {
            lMvpHandle = GLES20.glGetUniformLocation(lineProgram, "uMvp")
            lPosHandle = GLES20.glGetAttribLocation(lineProgram, "aPos")
            lColorHandle = GLES20.glGetAttribLocation(lineProgram, "aColor")
        } else {
            lMvpHandle = -1; lPosHandle = -1; lColorHandle = -1
        }

        outlineProgram = createProgram(OUTLINE_VS, OUTLINE_FS)
        if (outlineProgram > 0) {
            oMvpHandle = GLES20.glGetUniformLocation(outlineProgram, "uMvp")
            oPosHandle = GLES20.glGetAttribLocation(outlineProgram, "aPos")
            oColorHandle = GLES20.glGetUniformLocation(outlineProgram, "uColor")
        } else {
            oMvpHandle = -1; oPosHandle = -1; oColorHandle = -1
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = max(1, width)
        viewportHeight = max(1, height)
        GLES20.glViewport(0, 0, viewportWidth, viewportHeight)
    }

    fun submitMesh(mesh: VoxelMeshBuilder.VoxelMeshData, resetCamera: Boolean) {
        synchronized(meshLock) {
            pendingMesh = mesh to resetCamera
            lastUploadedMesh = mesh
        }
    }

    fun orbitBy(dxPx: Float, dyPx: Float) {
        hasPresetAnim = false
        val dYaw = -dxPx * 0.0085f
        val dPitch = dyPx * 0.0085f
        yaw += dYaw
        pitch = (pitch + dPitch).coerceIn(-1.50f, 1.50f)
        velYaw = dYaw * 0.45f
        velPitch = dPitch * 0.45f
    }

    fun zoomBy(scaleFactor: Float) {
        if (scaleFactor > 0.01f) {
            hasPresetAnim = false
            val maxDist = max(24f, modelSpan * 5.0f)
            distance = (distance / scaleFactor).coerceIn(2.0f, maxDist)
        }
    }

    fun zoomStep(zoomIn: Boolean) {
        val maxDist = max(24f, modelSpan * 5.0f)
        val factor = if (zoomIn) 1.28f else 1f / 1.28f
        val baseDist = if (hasPresetAnim) animDistance else distance
        val nextDist = (baseDist / factor).coerceIn(2.0f, maxDist)
        if (!hasPresetAnim) {
            animYaw = yaw
            animPitch = pitch
            animTargetX = targetX
            animTargetY = targetY
            animTargetZ = targetZ
        }
        animDistance = nextDist
        hasPresetAnim = true
        velYaw = 0f
        velPitch = 0f
    }

    fun panBy(dxPx: Float, dyPx: Float) {
        hasPresetAnim = false
        val panFactor = distance * 0.0018f
        val cosY = cos(yaw.toDouble()).toFloat()
        val sinY = sin(yaw.toDouble()).toFloat()
        val cosP = cos(pitch.toDouble()).toFloat()
        val sinP = sin(pitch.toDouble()).toFloat()
        val rightX = cosY
        val rightZ = -sinY
        val upX = -sinP * sinY
        val upY = cosP
        val upZ = -sinP * cosY
        targetX += (-rightX * dxPx + upX * dyPx) * panFactor
        targetY += (upY * dyPx) * panFactor
        targetZ += (-rightZ * dxPx + upZ * dyPx) * panFactor
        clampTarget()
    }

    private fun clampTarget() {
        val padXZ = max(3f, modelSpan * 0.65f)
        val padY = max(2.5f, modelSpan * 0.50f)
        targetX = targetX.coerceIn(-padXZ, structureSizeX + padXZ)
        targetY = targetY.coerceIn(-padY, structureSizeY + padY)
        targetZ = targetZ.coerceIn(-padXZ, structureSizeZ + padXZ)
    }

    private fun shortestAngleDelta(from: Float, to: Float): Float {
        val twoPi = (Math.PI * 2.0).toFloat()
        val pi = Math.PI.toFloat()
        var diff = (to - from) % twoPi
        if (diff > pi) diff -= twoPi
        if (diff < -pi) diff += twoPi
        return diff
    }

    fun applyCameraPreset(preset: CameraPreset) {
        animTargetX = defaultTargetX
        animTargetY = defaultTargetY
        animTargetZ = defaultTargetZ
        animDistance = defaultDistance
        velYaw = 0f
        velPitch = 0f
        when (preset) {
            CameraPreset.ISO -> { animYaw = 0.78f; animPitch = 0.46f }
            CameraPreset.FRONT -> { animYaw = 0f; animPitch = 0.14f }
            CameraPreset.BACK -> { animYaw = Math.PI.toFloat(); animPitch = 0.14f }
            CameraPreset.TOP -> { animYaw = 0f; animPitch = 1.48f }
            CameraPreset.SIDE -> { animYaw = 1.5707964f; animPitch = 0.18f }
        }
        hasPresetAnim = true
    }

    override fun onDrawFrame(gl: GL10?) {
        uploadPendingMeshIfNeeded()

        val nowNs = System.nanoTime()
        val dt = if (lastFrameTimeNs == 0L) {
            0.016f
        } else {
            ((nowNs - lastFrameTimeNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        }
        lastFrameTimeNs = nowNs

        if (hasPresetAnim) {
            val alpha = 1f - exp((-dt * 11f).toDouble()).toFloat()
            val dYaw = shortestAngleDelta(yaw, animYaw)
            val dPitch = animPitch - pitch
            val dDist = animDistance - distance
            val dTx = animTargetX - targetX
            val dTy = animTargetY - targetY
            val dTz = animTargetZ - targetZ
            yaw += dYaw * alpha
            pitch = (pitch + dPitch * alpha).coerceIn(-1.50f, 1.50f)
            distance += dDist * alpha
            targetX += dTx * alpha
            targetY += dTy * alpha
            targetZ += dTz * alpha
            if (abs(dYaw) < 0.003f && abs(dPitch) < 0.003f && abs(dDist) < 0.03f &&
                abs(dTx) < 0.02f && abs(dTy) < 0.02f && abs(dTz) < 0.02f
            ) {
                yaw = animYaw
                pitch = animPitch
                distance = animDistance
                targetX = animTargetX
                targetY = animTargetY
                targetZ = animTargetZ
                hasPresetAnim = false
            }
        } else if (!isInteracting) {
            if (autoRotate) {
                yaw += dt * 0.42f
                velYaw = 0f
                velPitch = 0f
            } else {
                yaw += velYaw
                pitch = (pitch + velPitch).coerceIn(-1.50f, 1.50f)
                velYaw *= 0.90f
                velPitch *= 0.90f
            }
        }

        if (viewportWidth <= 0 || viewportHeight <= 0) return

        if (!distance.isFinite() || distance <= 0.1f) distance = max(4f, defaultDistance)
        if (!yaw.isFinite()) yaw = 0.78f
        if (!pitch.isFinite()) pitch = 0.46f
        if (!targetX.isFinite()) targetX = defaultTargetX
        if (!targetY.isFinite()) targetY = defaultTargetY
        if (!targetZ.isFinite()) targetZ = defaultTargetZ

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val cp = cos(pitch.toDouble()).toFloat()
        val eyeX = targetX + distance * cp * sin(yaw.toDouble()).toFloat()
        val eyeY = targetY + distance * sin(pitch.toDouble()).toFloat()
        val eyeZ = targetZ + distance * cp * cos(yaw.toDouble()).toFloat()

        val aspect = viewportWidth.toFloat() / max(1, viewportHeight).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 45f, aspect, 0.2f, max(300f, modelSpan * 12f))
        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, targetX, targetY, targetZ, 0f, 1f, 0f)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        if (showGrid && gridVboId > 0 && gridVertexCount > 0) {
            drawGrid()
        }

        // Authentic 16x16 Minecraft block textures with proper depth & translucency
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDepthMask(true)
        GLES20.glDepthFunc(GLES20.GL_LESS)
        drawVoxelChunks(opaqueGpuChunks, isBlueprint = false)

        if (transGpuChunks.isNotEmpty()) {
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            GLES20.glDepthMask(false)
            drawVoxelChunks(transGpuChunks, isBlueprint = false)
            GLES20.glDepthMask(true)
            GLES20.glDisable(GLES20.GL_BLEND)
        }
    }

    private fun uploadPendingMeshIfNeeded() {
        val item = synchronized(meshLock) {
            val current = pendingMesh
            pendingMesh = null
            current
        } ?: return

        val (mesh, resetCam) = item
        deleteGpuChunks(opaqueGpuChunks)
        deleteGpuChunks(transGpuChunks)

        uploadChunks(mesh.opaqueChunks, opaqueGpuChunks)
        uploadChunks(mesh.translucentChunks, transGpuChunks)
        uploadTextureAtlas(mesh.atlasPixels, mesh.atlasSizePx, mesh.atlasTilesPerRow)
        rebuildGridBuffer(mesh.sizeX, mesh.sizeY, mesh.sizeZ)

        structureSizeX = max(1, mesh.sizeX).toFloat()
        structureSizeY = max(1, mesh.sizeY).toFloat()
        structureSizeZ = max(1, mesh.sizeZ).toFloat()
        defaultTargetX = mesh.sizeX * 0.5f
        defaultTargetY = mesh.sizeY * 0.45f
        defaultTargetZ = mesh.sizeZ * 0.5f
        modelSpan = max(max(mesh.sizeX, mesh.sizeY), max(mesh.sizeZ, 4)).toFloat()
        defaultDistance = modelSpan * 1.85f + 3f

        if (resetCam) {
            targetX = defaultTargetX
            targetY = defaultTargetY
            targetZ = defaultTargetZ
            distance = defaultDistance
            yaw = 0.78f
            pitch = 0.46f
            velYaw = 0f
            velPitch = 0f
            hasPresetAnim = false
        } else {
            clampTarget()
        }
    }

    private fun uploadChunks(source: List<VoxelMeshBuilder.MeshChunk>, dest: MutableList<GpuChunk>) {
        for (chunk in source) {
            if (chunk.vertices.isEmpty() || chunk.indices.isEmpty() || chunk.indexCount <= 0) continue
            if (chunk.vertices.size % VoxelMeshBuilder.FLOATS_PER_VERTEX != 0) continue
            if (chunk.indexCount > chunk.indices.size) continue

            val buffers = IntArray(2)
            GLES20.glGenBuffers(2, buffers, 0)
            val vbo = buffers[0]
            val ibo = buffers[1]
            if (vbo <= 0 || ibo <= 0) {
                val valid = buffers.filter { it > 0 }.toIntArray()
                if (valid.isNotEmpty()) GLES20.glDeleteBuffers(valid.size, valid, 0)
                continue
            }

            val vBuf: FloatBuffer = ByteBuffer.allocateDirect(chunk.vertices.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .put(chunk.vertices)
            vBuf.position(0)

            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, chunk.vertices.size * 4, vBuf, GLES20.GL_STATIC_DRAW)

            val iBuf: ShortBuffer = ByteBuffer.allocateDirect(chunk.indices.size * 2)
                .order(ByteOrder.nativeOrder())
                .asShortBuffer()
                .put(chunk.indices)
            iBuf.position(0)

            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
            GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, chunk.indices.size * 2, iBuf, GLES20.GL_STATIC_DRAW)

            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
            dest.add(GpuChunk(vbo, ibo, chunk.indexCount, 0, 0))
        }
    }

    private fun uploadTextureAtlas(pixels: IntArray, sizePx: Int, tilesPerRow: Int) {
        if (atlasTexId > 0) {
            GLES20.glDeleteTextures(1, intArrayOf(atlasTexId), 0)
            atlasTexId = 0
        }
        if (sizePx <= 0 || sizePx > maxTextureSize || pixels.size < sizePx * sizePx) return

        val texIds = IntArray(1)
        GLES20.glGenTextures(1, texIds, 0)
        if (texIds[0] <= 0) return
        atlasTexId = texIds[0]
        atlasTilesPerRow = max(1, tilesPerRow).toFloat()

        val pixelCount = sizePx * sizePx
        val rgbaBuffer = ByteBuffer.allocateDirect(pixelCount * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until pixelCount) {
            val argb = pixels[i]
            rgbaBuffer.put(((argb ushr 16) and 0xFF).toByte())
            rgbaBuffer.put(((argb ushr 8) and 0xFF).toByte())
            rgbaBuffer.put((argb and 0xFF).toByte())
            rgbaBuffer.put(((argb ushr 24) and 0xFF).toByte())
        }
        rgbaBuffer.position(0)

        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, atlasTexId)
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D,
            0,
            GLES20.GL_RGBA,
            sizePx,
            sizePx,
            0,
            GLES20.GL_RGBA,
            GLES20.GL_UNSIGNED_BYTE,
            rgbaBuffer,
        )
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
    }

    private fun deleteGpuChunks(chunks: MutableList<GpuChunk>) {
        if (chunks.isEmpty()) return
        val ids = ArrayList<Int>(chunks.size * 3)
        chunks.forEach { chunk ->
            if (chunk.vboId > 0) ids.add(chunk.vboId)
            if (chunk.iboId > 0) ids.add(chunk.iboId)
            if (chunk.lineIboId > 0) ids.add(chunk.lineIboId)
        }
        if (ids.isNotEmpty()) {
            GLES20.glDeleteBuffers(ids.size, ids.toIntArray(), 0)
        }
        chunks.clear()
    }

    private fun rebuildGridBuffer(sx: Int, sy: Int, sz: Int) {
        if (gridVboId != 0) {
            GLES20.glDeleteBuffers(1, intArrayOf(gridVboId), 0)
            gridVboId = 0
        }

        val pad = max(2, (max(sx, sz) * 0.25f).roundToInt())
        val minX = -pad
        val maxX = sx + pad
        val minZ = -pad
        val maxZ = sz + pad

        val lines = ArrayList<Float>(1024)
        fun pushLine(x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float, r: Float, g: Float, b: Float, a: Float) {
            lines.add(x1); lines.add(y1); lines.add(z1); lines.add(r); lines.add(g); lines.add(b); lines.add(a)
            lines.add(x2); lines.add(y2); lines.add(z2); lines.add(r); lines.add(g); lines.add(b); lines.add(a)
        }

        for (x in minX..maxX) {
            val major = (x == 0 || x == sx)
            pushLine(
                x.toFloat(), -0.01f, minZ.toFloat(),
                x.toFloat(), -0.01f, maxZ.toFloat(),
                if (major) 0.14f else 0.18f,
                if (major) 0.56f else 0.26f,
                if (major) 0.85f else 0.40f,
                if (major) 0.55f else 0.18f,
            )
        }
        for (z in minZ..maxZ) {
            val major = (z == 0 || z == sz)
            pushLine(
                minX.toFloat(), -0.01f, z.toFloat(),
                maxX.toFloat(), -0.01f, z.toFloat(),
                if (major) 0.14f else 0.18f,
                if (major) 0.56f else 0.26f,
                if (major) 0.85f else 0.40f,
                if (major) 0.55f else 0.18f,
            )
        }

        val ax = max(3f, sx * 0.45f)
        val ay = max(3f, sy * 0.45f)
        val az = max(3f, sz * 0.45f)
        pushLine(0f, 0.02f, 0f, ax, 0.02f, 0f, 0.95f, 0.28f, 0.28f, 0.85f)
        pushLine(0f, 0.02f, 0f, 0f, ay, 0f, 0.06f, 0.85f, 0.52f, 0.85f)
        pushLine(0f, 0.02f, 0f, 0f, 0.02f, az, 0.22f, 0.78f, 1.0f, 0.90f)

        val arr = lines.toFloatArray()
        if (arr.isEmpty()) {
            gridVertexCount = 0
            return
        }
        gridVertexCount = arr.size / 7

        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        if (ids[0] <= 0) {
            gridVertexCount = 0
            return
        }
        gridVboId = ids[0]

        val buf = ByteBuffer.allocateDirect(arr.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(arr)
        buf.position(0)

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, gridVboId)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, arr.size * 4, buf, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun drawGrid() {
        if (lineProgram <= 0 || gridVboId <= 0 || gridVertexCount <= 0 ||
            lMvpHandle < 0 || lPosHandle < 0 || lColorHandle < 0
        ) return

        GLES20.glUseProgram(lineProgram)
        GLES20.glLineWidth(1.0f)
        GLES20.glUniformMatrix4fv(lMvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, gridVboId)

        val stride = 7 * 4
        GLES20.glEnableVertexAttribArray(lPosHandle)
        GLES20.glVertexAttribPointer(lPosHandle, 3, GLES20.GL_FLOAT, false, stride, 0)
        GLES20.glEnableVertexAttribArray(lColorHandle)
        GLES20.glVertexAttribPointer(lColorHandle, 4, GLES20.GL_FLOAT, false, stride, 12)

        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, gridVertexCount)
        GLES20.glDisable(GLES20.GL_BLEND)

        GLES20.glDisableVertexAttribArray(lPosHandle)
        GLES20.glDisableVertexAttribArray(lColorHandle)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glUseProgram(0)
    }

    private fun drawVoxelChunks(chunks: List<GpuChunk>, isBlueprint: Boolean) {
        if (chunks.isEmpty() || voxelProgram <= 0 || atlasTexId <= 0) return
        if (vMvpHandle < 0 || vAtlasHandle < 0 || vTilesPerRowHandle < 0 || vRenderModeHandle < 0 ||
            vPosHandle < 0 || vNormHandle < 0 || vUvHandle < 0 || vColorHandle < 0 ||
            vStyleHandle < 0 || vSpanHandle < 0
        ) return

        GLES20.glUseProgram(voxelProgram)
        GLES20.glUniformMatrix4fv(vMvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, atlasTexId)
        GLES20.glUniform1i(vAtlasHandle, 0)
        GLES20.glUniform1f(vTilesPerRowHandle, atlasTilesPerRow)
        GLES20.glUniform1f(vRenderModeHandle, if (isBlueprint) 1.0f else 0.0f)

        val stride = VoxelMeshBuilder.FLOATS_PER_VERTEX * 4
        GLES20.glEnableVertexAttribArray(vPosHandle)
        GLES20.glEnableVertexAttribArray(vNormHandle)
        GLES20.glEnableVertexAttribArray(vUvHandle)
        GLES20.glEnableVertexAttribArray(vColorHandle)
        GLES20.glEnableVertexAttribArray(vStyleHandle)
        GLES20.glEnableVertexAttribArray(vSpanHandle)

        for (chunk in chunks) {
            if (chunk.vboId <= 0 || chunk.iboId <= 0 || chunk.indexCount <= 0) continue
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, chunk.vboId)
            GLES20.glVertexAttribPointer(vPosHandle, 3, GLES20.GL_FLOAT, false, stride, 0)
            GLES20.glVertexAttribPointer(vNormHandle, 3, GLES20.GL_FLOAT, false, stride, 12)
            GLES20.glVertexAttribPointer(vUvHandle, 2, GLES20.GL_FLOAT, false, stride, 24)
            GLES20.glVertexAttribPointer(vColorHandle, 4, GLES20.GL_FLOAT, false, stride, 32)
            GLES20.glVertexAttribPointer(vStyleHandle, 1, GLES20.GL_FLOAT, false, stride, 48)
            GLES20.glVertexAttribPointer(vSpanHandle, 2, GLES20.GL_FLOAT, false, stride, 52)

            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, chunk.iboId)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, chunk.indexCount, GLES20.GL_UNSIGNED_SHORT, 0)
        }

        GLES20.glDisableVertexAttribArray(vPosHandle)
        GLES20.glDisableVertexAttribArray(vNormHandle)
        GLES20.glDisableVertexAttribArray(vUvHandle)
        GLES20.glDisableVertexAttribArray(vColorHandle)
        GLES20.glDisableVertexAttribArray(vStyleHandle)
        GLES20.glDisableVertexAttribArray(vSpanHandle)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        GLES20.glUseProgram(0)
    }

    private fun drawOutlineChunks(
        chunks: List<GpuChunk>,
        r: Float,
        g: Float,
        b: Float,
        a: Float,
        writeDepth: Boolean,
    ) {
        if (chunks.isEmpty() || outlineProgram <= 0 || oMvpHandle < 0 || oPosHandle < 0 || oColorHandle < 0) return
        GLES20.glUseProgram(outlineProgram)
        GLES20.glUniformMatrix4fv(oMvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniform4f(oColorHandle, r, g, b, a)
        GLES20.glLineWidth(min(2.5f, maxLineWidth))
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glDepthMask(writeDepth)

        val stride = VoxelMeshBuilder.FLOATS_PER_VERTEX * 4
        GLES20.glEnableVertexAttribArray(oPosHandle)
        for (chunk in chunks) {
            if (chunk.vboId <= 0 || chunk.lineIboId <= 0 || chunk.lineIndexCount <= 0) continue
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, chunk.vboId)
            GLES20.glVertexAttribPointer(oPosHandle, 3, GLES20.GL_FLOAT, false, stride, 0)

            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, chunk.lineIboId)
            GLES20.glDrawElements(GLES20.GL_LINES, chunk.lineIndexCount, GLES20.GL_UNSIGNED_SHORT, 0)
        }
        GLES20.glDisableVertexAttribArray(oPosHandle)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        GLES20.glDepthFunc(GLES20.GL_LESS)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glUseProgram(0)
    }

    private fun createProgram(vsSrc: String, fsSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vsSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsSrc)
        if (vs <= 0 || fs <= 0) {
            if (vs > 0) GLES20.glDeleteShader(vs)
            if (fs > 0) GLES20.glDeleteShader(fs)
            return 0
        }
        val prog = GLES20.glCreateProgram()
        if (prog <= 0) {
            GLES20.glDeleteShader(vs)
            GLES20.glDeleteShader(fs)
            return 0
        }
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        val status = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, status, 0)
        GLES20.glDetachShader(prog, vs)
        GLES20.glDetachShader(prog, fs)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        if (status[0] == 0) {
            Log.e("StructureGlRenderer", "Program link failed: ${GLES20.glGetProgramInfoLog(prog)}")
            GLES20.glDeleteProgram(prog)
            return 0
        }
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        if (shader <= 0) return 0
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("StructureGlRenderer", "Shader compile failed: ${GLES20.glGetShaderInfoLog(shader)}")
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    companion object {
        private const val VOXEL_VS = """
            attribute vec3 aPos;
            attribute vec3 aNormal;
            attribute vec2 aUv;
            attribute vec4 aColor;
            attribute float aStyle;
            attribute vec2 aFaceSpan;
            uniform mat4 uMvp;
            varying vec3 vNormal;
            varying vec2 vUv;
            varying vec4 vColor;
            varying float vStyle;
            varying vec2 vFaceSpan;
            void main() {
                gl_Position = uMvp * vec4(aPos, 1.0);
                vNormal = aNormal;
                vUv = aUv;
                vColor = aColor;
                vStyle = aStyle;
                vFaceSpan = aFaceSpan;
            }
        """

        private const val VOXEL_FS = """
            precision mediump float;
            uniform sampler2D uAtlasTex;
            uniform float uTilesPerRow;
            uniform float uRenderMode;
            varying vec3 vNormal;
            varying vec2 vUv;
            varying vec4 vColor;
            varying float vStyle;
            varying vec2 vFaceSpan;

            void main() {
                float nLen = max(length(vNormal), 0.0001);
                vec3 n = vNormal / nLen;
                vec3 sunDir = normalize(vec3(0.55, 0.85, 0.45));
                float sun = max(dot(n, sunDir), 0.0);
                float hemi = 0.76 + 0.16 * n.y;
                float shade = clamp(hemi + 0.20 * sun, 0.62, 1.06);

                if (uRenderMode < 0.5) {
                    // Crisp 16x16 Minecraft block texture rendering
                    float idx = floor(vStyle + 0.5);
                    float tiles = max(1.0, uTilesPerRow);
                    float col = mod(idx, tiles);
                    float row = floor(idx / tiles);
                    vec2 span = max(vFaceSpan, vec2(0.01));
                    float rawU = (vFaceSpan.x >= 0.49) ? vUv.x : (vUv.x / span.x);
                    float rawV = (vFaceSpan.y >= 0.49) ? vUv.y : (vUv.y / span.y);
                    float pad = 0.002;
                    float u = clamp(rawU, pad, 1.0 - pad);
                    float v = clamp(1.0 - rawV, pad, 1.0 - pad);
                    vec2 atlasUv = (vec2(col, row) + vec2(u, v)) / tiles;
                    vec4 texel = texture2D(uAtlasTex, atlasUv);
                    if (texel.a < 0.08) discard;
                    gl_FragColor = vec4(texel.rgb * shade, texel.a);
                } else {
                    // Transparent glassy block faces with bright glowing electric-blue outline
                    vec3 faceRgb = vec3(0.45, 0.80, 1.0) * shade;
                    float faceAlpha = vColor.a < 0.95 ? 0.05 : 0.08;

                    float dX = min(vUv.x, max(0.0, vFaceSpan.x - vUv.x));
                    float dY = min(vUv.y, max(0.0, vFaceSpan.y - vUv.y));
                    float edgeDist = min(dX, dY);
                    float minSpan = max(0.02, min(vFaceSpan.x, vFaceSpan.y));
                    float outlineW = min(0.042, minSpan * 0.20);
                    float edgeLine = 1.0 - smoothstep(outlineW * 0.30, outlineW, edgeDist);
                    float edgeGlow = (1.0 - smoothstep(outlineW, outlineW * 2.1, edgeDist)) * 0.28;

                    vec3 neonBlue = vec3(0.16, 0.82, 1.0);
                    vec3 finalRgb = mix(faceRgb, neonBlue, clamp(edgeLine + edgeGlow, 0.0, 1.0));
                    float finalAlpha = clamp(max(faceAlpha, edgeLine * 0.94 + edgeGlow * 0.45), 0.0, 1.0);
                    gl_FragColor = vec4(finalRgb, finalAlpha);
                }
            }
        """

        private const val LINE_VS = """
            attribute vec3 aPos;
            attribute vec4 aColor;
            uniform mat4 uMvp;
            varying vec4 vColor;
            void main() {
                gl_Position = uMvp * vec4(aPos, 1.0);
                vColor = aColor;
            }
        """

        private const val LINE_FS = """
            precision mediump float;
            varying vec4 vColor;
            void main() {
                gl_FragColor = vColor;
            }
        """

        private const val OUTLINE_VS = """
            attribute vec3 aPos;
            uniform mat4 uMvp;
            void main() {
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val OUTLINE_FS = """
            precision mediump float;
            uniform vec4 uColor;
            void main() {
                gl_FragColor = uColor;
            }
        """
    }
}
