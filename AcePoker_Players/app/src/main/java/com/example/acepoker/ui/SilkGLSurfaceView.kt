package com.example.acepoker.ui

import android.content.Context
import android.graphics.PixelFormat
import android.util.AttributeSet
import android.view.SurfaceHolder
import android.opengl.GLSurfaceView

class SilkOptions(
    val speed: Float = 5f,
    val scale: Float = 1f,
    val noiseIntensity: Float = 1.5f,
    val rotation: Float = 0f,
    val color: FloatArray = floatArrayOf(0.482f, 0.455f, 0.506f) // #7B7481
)

class SilkGLSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : GLSurfaceView(context, attrs) {

    private val renderer = SilkRenderer()

    init {
        // Прозрачный фон + OpenGL ES 2.0
        setEGLContextClientVersion(2)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        setZOrderOnTop(false) // мы фон кладём СЗАДИ формы
        setEGLConfigChooser(8, 8, 8, 8, 16, 0) // RGBA8888 + depth
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun setOptions(options: SilkOptions) {
        renderer.setOptions(options)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        super.surfaceDestroyed(holder)
        onPause()
    }
}
