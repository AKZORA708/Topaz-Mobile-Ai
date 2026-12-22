package com.example.engine

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.Matrix
import android.view.Surface
import com.example.data.model.EnhancementConfig
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Hardware-accelerated EGL14 + OpenGL ES 2.0 pipeline connecting a MediaCodec
 * decoder SurfaceTexture to a MediaCodec encoder InputSurface.
 */
class OpenGlEnhancementPipeline(
    private val encoderInputSurface: Surface,
    private val sourceWidth: Int,
    private val sourceHeight: Int,
    private val targetWidth: Int,
    private val targetHeight: Int,
    private val config: EnhancementConfig
) : SurfaceTexture.OnFrameAvailableListener {

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    private var program = 0
    private var textureId = 0

    private var aPositionHandle = 0
    private var aTexCoordHandle = 0
    private var uMVPMatrixHandle = 0
    private var uSTMatrixHandle = 0
    private var uTexelSizeHandle = 0
    private var uDenoiseHandle = 0
    private var uSharpenHandle = 0
    private var uFaceEnhanceHandle = 0
    private var uBrightnessHandle = 0
    private var uContrastHandle = 0
    private var uSaturationHandle = 0
    private var uWhiteBalanceHandle = 0
    private var uUpscaleBoostHandle = 0

    private val mvpMatrix = FloatArray(16)
    private val stMatrix = FloatArray(16)

    private val vertexData = floatArrayOf(
        // X, Y, Z,    U, V
        -1f, -1f, 0f,  0f, 0f,
         1f, -1f, 0f,  1f, 0f,
        -1f,  1f, 0f,  0f, 1f,
         1f,  1f, 0f,  1f, 1f
    )
    private val vertexBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(vertexData.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(vertexData)
            position(0)
        }

    private var surfaceTexture: SurfaceTexture? = null
    var decoderSurface: Surface? = null
        private set

    private val frameSyncLock = ReentrantLock()
    private val frameAvailableCondition = frameSyncLock.newCondition()
    private var frameAvailable = false

    init {
        initEgl()
        initGlResources()
        val st = SurfaceTexture(textureId)
        st.setOnFrameAvailableListener(this)
        surfaceTexture = st
        decoderSurface = Surface(st)
        Matrix.setIdentityM(mvpMatrix, 0)
        Matrix.setIdentityM(stMatrix, 0)
    }

    private fun initEgl() {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(eglDisplay != EGL14.EGL_NO_DISPLAY) { "Unable to get EGL14 display." }

        val version = IntArray(2)
        check(EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
            "Unable to initialize EGL14."
        }

        val configAttribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGLExt.EGL_RECORDABLE_ANDROID, 1,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        check(EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0)) {
            "Unable to choose EGL recordable RGB8888 config."
        }
        val chosenConfig = configs[0] ?: error("No suitable EGL config returned.")

        val contextAttribs = intArrayOf(
            EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
            EGL14.EGL_NONE
        )
        eglContext = EGL14.eglCreateContext(eglDisplay, chosenConfig, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
        check(eglContext != EGL14.EGL_NO_CONTEXT) { "Failed to create EGL context." }

        val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
        eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, chosenConfig, encoderInputSurface, surfaceAttribs, 0)
        check(eglSurface != EGL14.EGL_NO_SURFACE) { "Failed to create EGL window surface." }

        check(EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
            "eglMakeCurrent failed."
        }
    }

    private fun initGlResources() {
        program = createProgram(GlShaderPrograms.VERTEX_SHADER, GlShaderPrograms.FRAGMENT_ENHANCE_SHADER)
        aPositionHandle = GLES20.glGetAttribLocation(program, "aPosition")
        aTexCoordHandle = GLES20.glGetAttribLocation(program, "aTextureCoord")
        uMVPMatrixHandle = GLES20.glGetUniformLocation(program, "uMVPMatrix")
        uSTMatrixHandle = GLES20.glGetUniformLocation(program, "uSTMatrix")
        uTexelSizeHandle = GLES20.glGetUniformLocation(program, "uTexelSize")
        uDenoiseHandle = GLES20.glGetUniformLocation(program, "uDenoise")
        uSharpenHandle = GLES20.glGetUniformLocation(program, "uSharpen")
        uFaceEnhanceHandle = GLES20.glGetUniformLocation(program, "uFaceEnhance")
        uBrightnessHandle = GLES20.glGetUniformLocation(program, "uBrightness")
        uContrastHandle = GLES20.glGetUniformLocation(program, "uContrast")
        uSaturationHandle = GLES20.glGetUniformLocation(program, "uSaturation")
        uWhiteBalanceHandle = GLES20.glGetUniformLocation(program, "uWhiteBalance")
        uUpscaleBoostHandle = GLES20.glGetUniformLocation(program, "uUpscaleBoost")

        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        textureId = textures[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    }

    override fun onFrameAvailable(st: SurfaceTexture?) {
        frameSyncLock.withLock {
            frameAvailable = true
            frameAvailableCondition.signalAll()
        }
    }

    fun awaitNewImage(timeoutMs: Long = 2500L) {
        frameSyncLock.withLock {
            val deadlineNs = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            while (!frameAvailable) {
                val remainingNs = deadlineNs - System.nanoTime()
                if (remainingNs <= 0L) {
                    error("Timed out waiting for decoded video frame.")
                }
                frameAvailableCondition.awaitNanos(remainingNs)
            }
            frameAvailable = false
        }
        surfaceTexture?.updateTexImage()
        surfaceTexture?.getTransformMatrix(stMatrix)
    }

    fun drawEnhancedFrame(presentationTimeNs: Long) {
        GLES20.glViewport(0, 0, targetWidth, targetHeight)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)

        vertexBuffer.position(0)
        GLES20.glVertexAttribPointer(aPositionHandle, 3, GLES20.GL_FLOAT, false, 20, vertexBuffer)
        GLES20.glEnableVertexAttribArray(aPositionHandle)

        vertexBuffer.position(3)
        GLES20.glVertexAttribPointer(aTexCoordHandle, 2, GLES20.GL_FLOAT, false, 20, vertexBuffer)
        GLES20.glEnableVertexAttribArray(aTexCoordHandle)

        GLES20.glUniformMatrix4fv(uMVPMatrixHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uSTMatrixHandle, 1, false, stMatrix, 0)

        val texelX = 1f / sourceWidth.coerceAtLeast(1).toFloat()
        val texelY = 1f / sourceHeight.coerceAtLeast(1).toFloat()
        GLES20.glUniform2f(uTexelSizeHandle, texelX, texelY)

        val upscaleRatio = maxOf(
            targetWidth.toFloat() / sourceWidth.coerceAtLeast(1),
            targetHeight.toFloat() / sourceHeight.coerceAtLeast(1)
        )
        val upscaleBoost = ((upscaleRatio - 1f) / 1f).coerceIn(0f, 1f)

        GLES20.glUniform1f(uDenoiseHandle, config.denoiseStrength.coerceIn(0f, 1f))
        GLES20.glUniform1f(uSharpenHandle, config.sharpenStrength.coerceIn(0f, 1f))
        GLES20.glUniform1f(uFaceEnhanceHandle, config.faceEnhancementStrength.coerceIn(0f, 1f))
        GLES20.glUniform1f(uBrightnessHandle, config.brightness.coerceIn(-0.5f, 0.5f))
        GLES20.glUniform1f(uContrastHandle, config.contrast.coerceIn(0.5f, 1.6f))
        GLES20.glUniform1f(uSaturationHandle, config.saturation.coerceIn(0f, 1.8f))
        GLES20.glUniform1f(uWhiteBalanceHandle, config.whiteBalance.coerceIn(-0.5f, 0.5f))
        GLES20.glUniform1f(uUpscaleBoostHandle, upscaleBoost)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, presentationTimeNs)
        EGL14.eglSwapBuffers(eglDisplay, eglSurface)
    }

    fun release() {
        runCatching { decoderSurface?.release() }
        runCatching { surfaceTexture?.release() }
        decoderSurface = null
        surfaceTexture = null

        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            runCatching {
                if (textureId != 0) GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
                if (program != 0) GLES20.glDeleteProgram(program)
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface)
                if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
                EGL14.eglTerminate(eglDisplay)
            }
        }
        eglDisplay = EGL14.EGL_NO_DISPLAY
        eglContext = EGL14.EGL_NO_CONTEXT
        eglSurface = EGL14.EGL_NO_SURFACE
    }

    private fun createProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vertexShader = loadShader(GLES20.GL_VERTEX_SHADER, vertexSrc)
        val fragmentShader = loadShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
        val prog = GLES20.glCreateProgram()
        check(prog != 0) { "Failed to create OpenGL program." }
        GLES20.glAttachShader(prog, vertexShader)
        GLES20.glAttachShader(prog, fragmentShader)
        GLES20.glLinkProgram(prog)
        val status = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetProgramInfoLog(prog)
            GLES20.glDeleteProgram(prog)
            error("GLSL link failed: $log")
        }
        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)
        return prog
    }

    private fun loadShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        check(shader != 0) { "Failed to create shader type $type." }
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            error("GLSL compile error: $log")
        }
        return shader
    }
}
