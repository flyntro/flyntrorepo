package com.flyntro.app.gl

import android.opengl.GLES30.*
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer

object GlUtil {
    fun floats(a: FloatArray): FloatBuffer = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(a); position(0) }
    fun shorts(a: ShortArray): ShortBuffer = ByteBuffer.allocateDirect(a.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().apply { put(a); position(0) }

    private fun shader(type: Int, src: String): Int {
        val s = glCreateShader(type); glShaderSource(s, src); glCompileShader(s)
        val ok = IntArray(1); glGetShaderiv(s, GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) { val log = glGetShaderInfoLog(s); Log.e("Flyntro", "shader: $log\n$src"); throw RuntimeException("shader: $log") }
        return s
    }

    fun program(vs: String, fs: String): Int {
        val p = glCreateProgram(); val v = shader(GL_VERTEX_SHADER, vs); val f = shader(GL_FRAGMENT_SHADER, fs)
        glAttachShader(p, v); glAttachShader(p, f); glLinkProgram(p)
        glDeleteShader(v); glDeleteShader(f)   // (they live on inside the program; the compiled sources are freed)
        val ok = IntArray(1); glGetProgramiv(p, GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) { val log = glGetProgramInfoLog(p); Log.e("Flyntro", "link: $log"); throw RuntimeException("link: $log") }
        return p
    }

    fun vbo(data: FloatArray): Int { val b = IntArray(1); glGenBuffers(1, b, 0); glBindBuffer(GL_ARRAY_BUFFER, b[0]); glBufferData(GL_ARRAY_BUFFER, data.size * 4, floats(data), GL_STATIC_DRAW); return b[0] }
    fun ibo(data: ShortArray): Int { val b = IntArray(1); glGenBuffers(1, b, 0); glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, b[0]); glBufferData(GL_ELEMENT_ARRAY_BUFFER, data.size * 2, shorts(data), GL_STATIC_DRAW); return b[0] }

    /** GLSL helpers shared by the shaders */
    const val SRGB = """
vec3 toSRGB(vec3 c) { c = max(c, vec3(0.0)); return mix(pow(c, vec3(0.41666)) * 1.055 - vec3(0.055), c * 12.92, vec3(lessThanEqual(c, vec3(0.0031308)))); }
"""
}
