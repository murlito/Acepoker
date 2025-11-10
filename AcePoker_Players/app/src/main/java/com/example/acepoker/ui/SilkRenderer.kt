package com.example.acepoker.ui

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import kotlin.math.PI
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

private fun compileShader(type: Int, src: String): Int {
    val id = GLES20.glCreateShader(type)
    GLES20.glShaderSource(id, src)
    GLES20.glCompileShader(id)
    val status = IntArray(1)
    GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, status, 0)
    if (status[0] == 0) {
        val log = GLES20.glGetShaderInfoLog(id)
        GLES20.glDeleteShader(id)
        throw RuntimeException("Shader compile error: $log")
    }
    return id
}

private fun linkProgram(vId: Int, fId: Int): Int {
    val program = GLES20.glCreateProgram()
    GLES20.glAttachShader(program, vId)
    GLES20.glAttachShader(program, fId)
    GLES20.glBindAttribLocation(program, 0, "aPosition")
    GLES20.glBindAttribLocation(program, 1, "aTexCoord")
    GLES20.glLinkProgram(program)
    val status = IntArray(1)
    GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
    if (status[0] == 0) {
        val log = GLES20.glGetProgramInfoLog(program)
        GLES20.glDeleteProgram(program)
        throw RuntimeException("Program link error: $log")
    }
    return program
}

class SilkRenderer : GLSurfaceView.Renderer {

    private var program = 0

    // атрибуты
    private var aPos = 0
    private var aUv  = 0

    // униформы
    private var uTime = 0
    private var uColor = 0
    private var uSpeed = 0
    private var uScale = 0
    private var uRotation = 0
    private var uNoiseIntensity = 0
    private var uResolution = 0

    private var time = 0f
    private var lastNs = 0L

    private var options = SilkOptions()

    fun setOptions(o: SilkOptions) {
        options = o
    }

    // полный-экранный треугольный прямоугольник (двойной треугольник)
    private val vertices = floatArrayOf(
        // x, y,     u, v
        -1f, -1f,   0f, 0f,
        1f, -1f,   1f, 0f,
        -1f,  1f,   0f, 1f,
        1f,  1f,   1f, 1f
    )
    private val indices = shortArrayOf(0, 1, 2, 2, 1, 3)
    private val vb = java.nio.ByteBuffer.allocateDirect(vertices.size * 4)
        .order(java.nio.ByteOrder.nativeOrder())
        .asFloatBuffer().apply { put(vertices).position(0) }
    private val ib = java.nio.ByteBuffer.allocateDirect(indices.size * 2)
        .order(java.nio.ByteOrder.nativeOrder())
        .asShortBuffer().apply { put(indices).position(0) }

    private val VERT = """
        attribute vec4 aPosition;
        attribute vec2 aTexCoord;
        varying   vec2 vUv;
        void main(){
            vUv = aTexCoord;
            gl_Position = aPosition;
        }
    """.trimIndent()

    private val FRAG = """
        precision mediump float;
        varying vec2 vUv;

        uniform float uTime;
        uniform vec3  uColor;
        uniform float uSpeed;
        uniform float uScale;
        uniform float uRotation;
        uniform float uNoiseIntensity;
        uniform vec2  uResolution;

        const float E = 2.71828182845904523536;

        float noise(vec2 texCoord) {
          float G = E;
          vec2  r = (G * sin(G * texCoord));
          return fract(r.x * r.y * (1.0 + texCoord.x));
        }

        vec2 rotateUV(vec2 uv, float angle) {
          float c = cos(angle);
          float s = sin(angle);
          mat2  rot = mat2(c, -s, s, c);
          return rot * (uv - 0.5) + 0.5;
        }

        void main(){
          float rnd = noise(gl_FragCoord.xy);
          vec2 uv   = rotateUV(vUv, uRotation) * uScale;

          float tOffset = uSpeed * uTime;

          uv.y += 0.03 * sin(8.0 * uv.x - tOffset);

          float pattern = 0.6 +
             0.4 * sin(5.0 * (uv.x + uv.y +
                              cos(3.0 * uv.x + 5.0 * uv.y) +
                              0.02 * tOffset) +
                       sin(20.0 * (uv.x + uv.y - 0.1 * tOffset)));

          vec4 col = vec4(uColor, 1.0) * vec4(pattern) - rnd / 15.0 * uNoiseIntensity;
          col.a = 1.0;
          gl_FragColor = col;
        }
    """.trimIndent()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        val vId = compileShader(GLES20.GL_VERTEX_SHADER,   VERT)
        val fId = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAG)
        program = linkProgram(vId, fId)

        aPos = GLES20.glGetAttribLocation(program, "aPosition")
        aUv  = GLES20.glGetAttribLocation(program, "aTexCoord")

        uTime = GLES20.glGetUniformLocation(program, "uTime")
        uColor = GLES20.glGetUniformLocation(program, "uColor")
        uSpeed = GLES20.glGetUniformLocation(program, "uSpeed")
        uScale = GLES20.glGetUniformLocation(program, "uScale")
        uRotation = GLES20.glGetUniformLocation(program, "uRotation")
        uNoiseIntensity = GLES20.glGetUniformLocation(program, "uNoiseIntensity")
        uResolution = GLES20.glGetUniformLocation(program, "uResolution")

        GLES20.glClearColor(0f, 0f, 0f, 0f) // прозрачный бэкграунд
        lastNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        GLES20.glUseProgram(program)
        GLES20.glUniform2f(uResolution, width.toFloat(), height.toFloat())

        // параметры от пользователя
        GLES20.glUniform3f(uColor, options.color[0], options.color[1], options.color[2])
        GLES20.glUniform1f(uSpeed, options.speed)
        GLES20.glUniform1f(uScale, options.scale)
        GLES20.glUniform1f(uRotation, options.rotation)
        GLES20.glUniform1f(uNoiseIntensity, options.noiseIntensity)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt  = (now - lastNs) / 1_000_000_000f
        lastNs  = now
        time   += 0.1f * dt

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        GLES20.glUseProgram(program)
        GLES20.glUniform1f(uTime, time)

        vb.position(0)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 4 * 4, vb)
        GLES20.glEnableVertexAttribArray(aPos)

        vb.position(2)
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 4 * 4, vb)
        GLES20.glEnableVertexAttribArray(aUv)

        ib.position(0)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indices.size, GLES20.GL_UNSIGNED_SHORT, ib)
    }
}
