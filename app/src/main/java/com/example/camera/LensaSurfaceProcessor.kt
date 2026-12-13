package com.example.camera

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import androidx.camera.core.SurfaceOutput
import androidx.camera.core.SurfaceProcessor
import androidx.camera.core.SurfaceRequest
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class LensaSurfaceProcessor : SurfaceProcessor {

    private val glThread = HandlerThread("LensaGLThread").apply { start() }
    val glHandler = Handler(glThread.looper)

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglConfig: EGLConfig? = null
    private var tempPbufferSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    private var oesEngine: GlShaderEngine? = null
    private var tex2DEngine: GlShaderEngine? = null

    private val outputSurfaces = mutableMapOf<SurfaceOutput, OutputTarget>()
    private val inputSurfaces = mutableMapOf<SurfaceTexture, InputTarget>()
    private var activeSurfaceTexture: SurfaceTexture? = null
    private var activeInputSurface: Surface? = null
    private val texMatrix = FloatArray(16)
    private val startNanos = System.nanoTime()

    private val renderParamsRef = AtomicReference(GlRenderParams())
    private val released = AtomicBoolean(false)
    private val glExecutor = Executor { command ->
        if (!glHandler.post(command)) command.run()
    }

    private data class OutputTarget(
        val eglSurface: EGLSurface,
        val width: Int,
        val height: Int
    )

    private data class InputTarget(
        val surface: Surface,
        val textureId: Int,
        val cleanup: () -> Unit
    )

    init {
        val latch = CountDownLatch(1)
        glHandler.post {
            runCatching { initEgl() }
                .onFailure { Log.e(TAG, "Initial EGL setup failed; will retry when camera binds", it) }
            latch.countDown()
        }
        latch.await(2, TimeUnit.SECONDS)
    }

    fun updateRenderParams(params: GlRenderParams) {
        renderParamsRef.set(params)
    }

    override fun onInputSurface(request: SurfaceRequest) {
        glHandler.post {
            if (released.get()) {
                request.willNotProvideSurface()
                return@post
            }
            if (runCatching { ensureEglInitialized() }.isFailure) {
                request.willNotProvideSurface()
                return@post
            }
            val resolution = request.resolution
            val textureIds = IntArray(1)
            GLES20.glGenTextures(1, textureIds, 0)
            val textureId = textureIds[0]
            if (textureId == 0) {
                request.willNotProvideSurface()
                return@post
            }
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            val st = SurfaceTexture(textureId).apply {
                setDefaultBufferSize(resolution.width, resolution.height)
            }
            val surface = Surface(st)
            // Keep each input alive until CameraX reports that it is no longer in use.
            // Releasing the previous SurfaceTexture here can crash active preview/video
            // sessions during rapid camera rebinds.
            val surfaceReleased = AtomicBoolean(false)
            val cleanup = {
                if (surfaceReleased.compareAndSet(false, true)) {
                    st.setOnFrameAvailableListener(null)
                    inputSurfaces.remove(st)
                    st.release()
                    surface.release()
                    if (eglDisplay != EGL14.EGL_NO_DISPLAY && textureId != 0) {
                        GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
                    }
                    if (activeSurfaceTexture == st) activeSurfaceTexture = null
                    if (activeInputSurface == surface) activeInputSurface = null
                }
            }
            inputSurfaces[st] = InputTarget(surface, textureId, cleanup)
            activeSurfaceTexture = st
            activeInputSurface = surface

            st.setOnFrameAvailableListener({ texture ->
                if (!released.get()) renderFrame(texture)
            }, glHandler)

            request.provideSurface(surface, glExecutor) {
                postToGl(cleanup)
            }
        }
    }

    override fun onOutputSurface(surfaceOutput: SurfaceOutput) {
        glHandler.post {
            if (released.get()) {
                surfaceOutput.close()
                return@post
            }
            if (runCatching { ensureEglInitialized() }.isFailure) {
                surfaceOutput.close()
                return@post
            }
            val surface = surfaceOutput.getSurface(glExecutor) {
                postToGl {
                    outputSurfaces.remove(surfaceOutput)?.let { target ->
                        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                            EGL14.eglDestroySurface(eglDisplay, target.eglSurface)
                        }
                    }
                    surfaceOutput.close()
                }
            }
            val eglSurf = createWindowSurface(surface)
            if (eglSurf != EGL14.EGL_NO_SURFACE) {
                outputSurfaces[surfaceOutput] = OutputTarget(
                    eglSurface = eglSurf,
                    width = surfaceOutput.size.width,
                    height = surfaceOutput.size.height
                )
            } else {
                surfaceOutput.close()
            }
        }
    }

    fun renderBitmapOffscreen(source: Bitmap): Bitmap {
        if (released.get()) return source
        val width = source.width.coerceAtLeast(1)
        val height = source.height.coerceAtLeast(1)
        val resultRef = AtomicReference(source)
        val latch = CountDownLatch(1)
        val resultLock = Any()
        var abandoned = false

        val posted = glHandler.post {
            var pbuffer = EGL14.EGL_NO_SURFACE
            var textureId = 0
            try {
                if (released.get()) return@post
                ensureEglInitialized()
                val pbufferAttribs = intArrayOf(
                    EGL14.EGL_WIDTH, width,
                    EGL14.EGL_HEIGHT, height,
                    EGL14.EGL_NONE
                )
                pbuffer = EGL14.eglCreatePbufferSurface(eglDisplay, eglConfig, pbufferAttribs, 0)
                if (pbuffer == EGL14.EGL_NO_SURFACE) {
                    throw IllegalStateException("Unable to create offscreen EGL surface")
                }
                if (!EGL14.eglMakeCurrent(eglDisplay, pbuffer, pbuffer, eglContext)) {
                    throw IllegalStateException("Unable to activate offscreen EGL surface")
                }

                val engine = tex2DEngine ?: GlShaderEngine(isExternalOes = false).also {
                    if (!it.init()) throw IllegalStateException("Unable to initialize 2D GL shader")
                    tex2DEngine = it
                }
                val texIds = IntArray(1)
                GLES20.glGenTextures(1, texIds, 0)
                textureId = texIds[0]
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, source, 0)

                val identity = FloatArray(16)
                Matrix.setIdentityM(identity, 0)
                // Flip vertically so glReadPixels produces an upright bitmap.
                Matrix.scaleM(identity, 0, 1f, -1f, 1f)
                Matrix.translateM(identity, 0, 0f, -1f, 0f)

                val params = renderParamsRef.get().copy(
                    timeSec = ((System.nanoTime() - startNanos) / 1_000_000_000f) % 100f
                )
                engine.draw(textureId, identity, width, height, params)
                GLES20.glFinish()

                val pixelBuffer = ByteBuffer.allocateDirect(width * height * 4)
                    .order(ByteOrder.LITTLE_ENDIAN)
                GLES20.glReadPixels(
                    0, 0, width, height,
                    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixelBuffer
                )
                pixelBuffer.rewind()
                val outputBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                outputBitmap.copyPixelsFromBuffer(pixelBuffer)
                synchronized(resultLock) {
                    if (abandoned) {
                        outputBitmap.recycle()
                    } else {
                        resultRef.set(outputBitmap)
                    }
                }
            } catch (error: Exception) {
                Log.w(TAG, "Offscreen GL bitmap pass fallback to source", error)
            } finally {
                if (textureId != 0) {
                    runCatching { GLES20.glDeleteTextures(1, intArrayOf(textureId), 0) }
                }
                if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                    runCatching { makeDefaultCurrent() }
                    if (pbuffer != EGL14.EGL_NO_SURFACE) {
                        runCatching { EGL14.eglDestroySurface(eglDisplay, pbuffer) }
                    }
                }
                latch.countDown()
            }
        }

        if (!posted) return source
        if (!latch.await(4, TimeUnit.SECONDS)) {
            synchronized(resultLock) {
                abandoned = true
                val lateResult = resultRef.getAndSet(source)
                if (lateResult !== source && !lateResult.isRecycled) lateResult.recycle()
            }
            return source
        }
        return resultRef.get()
    }

    private fun renderFrame(st: SurfaceTexture) {
        if (eglDisplay == EGL14.EGL_NO_DISPLAY) return
        makeDefaultCurrent()
        runCatching {
            st.updateTexImage()
            st.getTransformMatrix(texMatrix)
        }.onFailure { return }

        val inputTarget = inputSurfaces[st] ?: return
        val engine = oesEngine ?: return
        val elapsedSec = ((System.nanoTime() - startNanos) / 1_000_000_000f) % 100f
        val params = renderParamsRef.get().copy(timeSec = elapsedSec)

        outputSurfaces.forEach { (surfaceOut, target) ->
            EGL14.eglMakeCurrent(eglDisplay, target.eglSurface, target.eglSurface, eglContext)
            val outputMatrix = FloatArray(16)
            surfaceOut.updateTransformMatrix(outputMatrix, texMatrix)
            engine.draw(inputTarget.textureId, outputMatrix, target.width, target.height, params)
            EGL14.eglSwapBuffers(eglDisplay, target.eglSurface)
        }
    }

    private fun initEgl() {
        try {
    
            val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            check(display != EGL14.EGL_NO_DISPLAY) { "EGL display unavailable" }
            eglDisplay = display
    
            val version = IntArray(2)
            check(EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) { "EGL initialize failed" }
    
            val attribList = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL_RECORDABLE_ANDROID, 1,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            check(EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, 1, numConfigs, 0) &&
                numConfigs[0] > 0 && configs[0] != null) { "No compatible EGL config" }
            eglConfig = configs[0]
    
            val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            check(eglContext != EGL14.EGL_NO_CONTEXT) { "EGL context creation failed" }
    
            val pbufferAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
            tempPbufferSurface = EGL14.eglCreatePbufferSurface(eglDisplay, eglConfig, pbufferAttribs, 0)
            check(tempPbufferSurface != EGL14.EGL_NO_SURFACE) { "EGL pbuffer creation failed" }
            check(EGL14.eglMakeCurrent(eglDisplay, tempPbufferSurface, tempPbufferSurface, eglContext)) {
                "EGL make-current failed"
            }
    
            val texIds = IntArray(1)
            GLES20.glGenTextures(1, texIds, 0)
            oesTextureId = texIds[0]
            check(oesTextureId != 0) { "External texture creation failed" }
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    
            oesEngine = GlShaderEngine(isExternalOes = true).apply {
                check(init()) { "External OES shader initialization failed" }
            }
            tex2DEngine = GlShaderEngine(isExternalOes = false).apply {
                check(init()) { "2D shader initialization failed" }
            }
        } catch (error: Throwable) {
            runCatching {
                if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                    if (tempPbufferSurface != EGL14.EGL_NO_SURFACE) {
                        EGL14.eglDestroySurface(eglDisplay, tempPbufferSurface)
                    }
                    if (eglContext != EGL14.EGL_NO_CONTEXT) {
                        EGL14.eglDestroyContext(eglDisplay, eglContext)
                    }
                    EGL14.eglTerminate(eglDisplay)
                }
            }
            tempPbufferSurface = EGL14.EGL_NO_SURFACE
            eglContext = EGL14.EGL_NO_CONTEXT
            eglDisplay = EGL14.EGL_NO_DISPLAY
            eglConfig = null
            oesEngine = null
            tex2DEngine = null
            throw error
        }
    }

    private fun ensureEglInitialized() {
        if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
            initEgl()
        }
    }

    private fun makeDefaultCurrent() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY && tempPbufferSurface != EGL14.EGL_NO_SURFACE) {
            EGL14.eglMakeCurrent(eglDisplay, tempPbufferSurface, tempPbufferSurface, eglContext)
        }
    }

    private fun createWindowSurface(surface: Surface): EGLSurface {
        val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
        return EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, surface, surfaceAttribs, 0)
    }

    private fun postToGl(action: () -> Unit) {
        if (!glHandler.post(action)) action()
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        val latch = CountDownLatch(1)
        postToGl {
            try {
                if (eglDisplay != EGL14.EGL_NO_DISPLAY) makeDefaultCurrent()
                outputSurfaces.values.forEach { target ->
                    if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                        EGL14.eglDestroySurface(eglDisplay, target.eglSurface)
                    }
                }
                outputSurfaces.clear()
                inputSurfaces.values.toList().forEach { it.cleanup() }
                inputSurfaces.clear()
                activeSurfaceTexture = null
                activeInputSurface = null
                oesEngine?.release()
                tex2DEngine?.release()
                oesEngine = null
                tex2DEngine = null
                if (oesTextureId != 0 && eglDisplay != EGL14.EGL_NO_DISPLAY) {
                    GLES20.glDeleteTextures(1, intArrayOf(oesTextureId), 0)
                }
                oesTextureId = 0
                if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    if (tempPbufferSurface != EGL14.EGL_NO_SURFACE) {
                        EGL14.eglDestroySurface(eglDisplay, tempPbufferSurface)
                    }
                    if (eglContext != EGL14.EGL_NO_CONTEXT) {
                        EGL14.eglDestroyContext(eglDisplay, eglContext)
                    }
                    EGL14.eglTerminate(eglDisplay)
                }
                tempPbufferSurface = EGL14.EGL_NO_SURFACE
                eglDisplay = EGL14.EGL_NO_DISPLAY
                eglContext = EGL14.EGL_NO_CONTEXT
            } catch (error: Throwable) {
                Log.w(TAG, "GL resource release failed", error)
            } finally {
                latch.countDown()
            }
        }
        latch.await(2, TimeUnit.SECONDS)
        glThread.quitSafely()
    }

    companion object {
        private const val TAG = "LensaSurfaceProcessor"
        private const val EGL_RECORDABLE_ANDROID = 0x3142
    }
}
