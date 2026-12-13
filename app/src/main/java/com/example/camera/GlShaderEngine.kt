package com.example.camera

import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.util.Log
import com.example.model.BeautySettings
import com.example.model.EffectSettings
import com.example.model.FilterPreset
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

data class GlRenderParams(
    val filterPreset: FilterPreset = FilterPreset.NATURAL,
    val effectSettings: EffectSettings = EffectSettings(),
    val beautySettings: BeautySettings = BeautySettings(),
    val portraitBlurStrength: Float = 0f,
    val faceCenterX: Float = 0.5f,
    val faceCenterY: Float = 0.45f,
    val faceRadius: Float = 0.25f,
    val hasFace: Boolean = false,
    val horizontalLockRad: Float = 0f,
    val autoEnhanceStrength: Float = 0f,
    val timeSec: Float = 0f,
    val mirrorHorizontal: Boolean = false
)

class GlShaderEngine(private val isExternalOes: Boolean) {

    private var program = 0
    private var positionHandle = 0
    private var texCoordHandle = 0
    private var texMatrixHandle = 0
    private var textureHandle = 0

    private var colorMatrixHandle = 0
    private var warmthHandle = 0
    private var tintHandle = 0
    private var contrastHandle = 0
    private var saturationHandle = 0
    private var fadeHandle = 0
    private var filterIntensityHandle = 0

    private var grainHandle = 0
    private var vignetteHandle = 0
    private var glowHandle = 0
    private var bloomHandle = 0
    private var lightLeakHandle = 0
    private var lensFlareHandle = 0
    private var softFocusHandle = 0
    private var chromaticHandle = 0
    private var shadowsHandle = 0
    private var midtonesHandle = 0
    private var highlightsHandle = 0

    private var beautyEnabledHandle = 0
    private var skinSmoothHandle = 0
    private var skinToneHandle = 0
    private var faceLightHandle = 0
    private var studioLightHandle = 0
    private var eyeTeethPopHandle = 0
    private var lipstickHandle = 0
    private var hairColorHandle = 0
    private var hairHueHandle = 0
    private var faceSlimHandle = 0

    private var portraitBlurHandle = 0
    private var faceCenterHandle = 0
    private var faceRadiusHandle = 0
    private var hasFaceHandle = 0
    private var horLockRadHandle = 0
    private var timeHandle = 0
    private var texelSizeHandle = 0
    private var mirrorHandle = 0

    private val vertexBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(QUAD_VERTICES.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(QUAD_VERTICES)
            position(0)
        }

    private val texCoordBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(QUAD_TEX_COORDS.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(QUAD_TEX_COORDS)
            position(0)
        }

    fun init(): Boolean {
        val fragmentSource = buildFragmentShader(isExternalOes)
        program = createProgram(VERTEX_SHADER, fragmentSource)
        if (program == 0) return false

        positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
        texCoordHandle = GLES20.glGetAttribLocation(program, "aTexCoord")
        texMatrixHandle = GLES20.glGetUniformLocation(program, "uTexMatrix")
        textureHandle = GLES20.glGetUniformLocation(program, "uTexture")

        colorMatrixHandle = GLES20.glGetUniformLocation(program, "uColorMatrix")
        warmthHandle = GLES20.glGetUniformLocation(program, "uWarmth")
        tintHandle = GLES20.glGetUniformLocation(program, "uTint")
        contrastHandle = GLES20.glGetUniformLocation(program, "uContrast")
        saturationHandle = GLES20.glGetUniformLocation(program, "uSaturation")
        fadeHandle = GLES20.glGetUniformLocation(program, "uFade")
        filterIntensityHandle = GLES20.glGetUniformLocation(program, "uFilterIntensity")

        grainHandle = GLES20.glGetUniformLocation(program, "uGrain")
        vignetteHandle = GLES20.glGetUniformLocation(program, "uVignette")
        glowHandle = GLES20.glGetUniformLocation(program, "uGlow")
        bloomHandle = GLES20.glGetUniformLocation(program, "uBloom")
        lightLeakHandle = GLES20.glGetUniformLocation(program, "uLightLeak")
        lensFlareHandle = GLES20.glGetUniformLocation(program, "uLensFlare")
        softFocusHandle = GLES20.glGetUniformLocation(program, "uSoftFocus")
        chromaticHandle = GLES20.glGetUniformLocation(program, "uChromatic")
        shadowsHandle = GLES20.glGetUniformLocation(program, "uShadows")
        midtonesHandle = GLES20.glGetUniformLocation(program, "uMidtones")
        highlightsHandle = GLES20.glGetUniformLocation(program, "uHighlights")

        beautyEnabledHandle = GLES20.glGetUniformLocation(program, "uBeautyEnabled")
        skinSmoothHandle = GLES20.glGetUniformLocation(program, "uSkinSmooth")
        skinToneHandle = GLES20.glGetUniformLocation(program, "uSkinTone")
        faceLightHandle = GLES20.glGetUniformLocation(program, "uFaceLight")
        studioLightHandle = GLES20.glGetUniformLocation(program, "uStudioLight")
        eyeTeethPopHandle = GLES20.glGetUniformLocation(program, "uEyeTeethPop")
        lipstickHandle = GLES20.glGetUniformLocation(program, "uLipstick")
        hairColorHandle = GLES20.glGetUniformLocation(program, "uHairColor")
        hairHueHandle = GLES20.glGetUniformLocation(program, "uHairHue")
        faceSlimHandle = GLES20.glGetUniformLocation(program, "uFaceSlim")

        portraitBlurHandle = GLES20.glGetUniformLocation(program, "uPortraitBlur")
        faceCenterHandle = GLES20.glGetUniformLocation(program, "uFaceCenter")
        faceRadiusHandle = GLES20.glGetUniformLocation(program, "uFaceRadius")
        hasFaceHandle = GLES20.glGetUniformLocation(program, "uHasFace")
        horLockRadHandle = GLES20.glGetUniformLocation(program, "uHorLockRad")
        timeHandle = GLES20.glGetUniformLocation(program, "uTime")
        texelSizeHandle = GLES20.glGetUniformLocation(program, "uTexelSize")
        mirrorHandle = GLES20.glGetUniformLocation(program, "uMirror")

        return true
    }

    fun draw(
        textureId: Int,
        texMatrix: FloatArray,
        width: Int,
        height: Int,
        params: GlRenderParams
    ) {
        if (program == 0) return

        GLES20.glViewport(0, 0, width, height)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        val target = if (isExternalOes) GLES11Ext.GL_TEXTURE_EXTERNAL_OES else GLES20.GL_TEXTURE_2D
        GLES20.glBindTexture(target, textureId)
        GLES20.glUniform1i(textureHandle, 0)
        GLES20.glUniformMatrix4fv(texMatrixHandle, 1, false, texMatrix, 0)

        val filter = params.filterPreset
        val effect = params.effectSettings
        val beauty = params.beautySettings

        GLES20.glUniformMatrix3fv(colorMatrixHandle, 1, false, filter.matrix, 0)
        GLES20.glUniform1f(warmthHandle, filter.warmth + params.autoEnhanceStrength * 0.04f)
        GLES20.glUniform1f(tintHandle, filter.tint)
        GLES20.glUniform1f(contrastHandle, filter.contrast + params.autoEnhanceStrength * 0.06f)
        GLES20.glUniform1f(saturationHandle, filter.saturation + params.autoEnhanceStrength * 0.06f)
        GLES20.glUniform1f(fadeHandle, filter.fade)
        GLES20.glUniform1f(filterIntensityHandle, effect.filterIntensity)

        GLES20.glUniform1f(grainHandle, effect.grain)
        GLES20.glUniform1f(vignetteHandle, (effect.vignette + filter.vignetteBoost * effect.filterIntensity).coerceIn(0f, 1f))
        GLES20.glUniform1f(glowHandle, effect.glow)
        GLES20.glUniform1f(bloomHandle, effect.bloom)
        GLES20.glUniform1f(lightLeakHandle, effect.lightLeak)
        GLES20.glUniform1f(lensFlareHandle, effect.lensFlare)
        GLES20.glUniform1f(softFocusHandle, effect.softFocus)
        GLES20.glUniform1f(chromaticHandle, effect.chromaticAberration)
        GLES20.glUniform1f(shadowsHandle, effect.shadows)
        GLES20.glUniform1f(midtonesHandle, effect.midtones)
        GLES20.glUniform1f(highlightsHandle, effect.highlights)

        val bActive = if (beauty.enabled) 1f else 0f
        GLES20.glUniform1f(beautyEnabledHandle, bActive)
        val smooth = ((beauty.naturalBeauty * 0.6f + beauty.skinSmoothing + beauty.blemishRemoval * 0.7f)
            .coerceIn(0f, 1.5f)) * bActive
        GLES20.glUniform1f(skinSmoothHandle, smooth)
        GLES20.glUniform1f(skinToneHandle, (beauty.skinTone - 0.5f) * 2f * bActive + beauty.skinEnhancement * 0.15f * bActive)
        GLES20.glUniform1f(faceLightHandle, beauty.faceLighting * bActive)
        GLES20.glUniform1f(studioLightHandle, beauty.studioLighting * bActive)
        GLES20.glUniform1f(eyeTeethPopHandle, ((beauty.eyeEnhancement + beauty.teethWhitening + beauty.eyebrow * 0.5f + beauty.eyelash * 0.5f) * 0.5f).coerceIn(0f, 1f) * bActive)
        GLES20.glUniform1f(lipstickHandle, beauty.lipstick * bActive)
        GLES20.glUniform1f(hairColorHandle, beauty.hairColor * bActive)
        GLES20.glUniform1f(hairHueHandle, beauty.hairColorHue)
        GLES20.glUniform1f(faceSlimHandle, ((beauty.faceSlimming + beauty.faceReshape) * 0.5f).coerceIn(0f, 1f) * bActive)

        GLES20.glUniform1f(portraitBlurHandle, params.portraitBlurStrength)
        GLES20.glUniform2f(faceCenterHandle, params.faceCenterX, params.faceCenterY)
        GLES20.glUniform1f(faceRadiusHandle, params.faceRadius.coerceAtLeast(0.16f))
        GLES20.glUniform1f(hasFaceHandle, if (params.hasFace) 1f else 0f)
        GLES20.glUniform1f(horLockRadHandle, params.horizontalLockRad)
        GLES20.glUniform1f(timeHandle, params.timeSec)
        GLES20.glUniform2f(texelSizeHandle, 1f / width.coerceAtLeast(1), 1f / height.coerceAtLeast(1))
        GLES20.glUniform1f(mirrorHandle, if (params.mirrorHorizontal) 1f else 0f)

        vertexBuffer.position(0)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)

        texCoordBuffer.position(0)
        GLES20.glEnableVertexAttribArray(texCoordHandle)
        GLES20.glVertexAttribPointer(texCoordHandle, 2, GLES20.GL_FLOAT, false, 0, texCoordBuffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(positionHandle)
        GLES20.glDisableVertexAttribArray(texCoordHandle)
        GLES20.glBindTexture(target, 0)
    }

    fun release() {
        if (program != 0) {
            GLES20.glDeleteProgram(program)
            program = 0
        }
    }

    private fun createProgram(vertexSource: String, fragmentSource: String): Int {
        val vShader = loadShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        if (vShader == 0) return 0
        val fShader = loadShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        if (fShader == 0) return 0
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vShader)
        GLES20.glAttachShader(prog, fShader)
        GLES20.glLinkProgram(prog)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] != GLES20.GL_TRUE) {
            Log.e(TAG, "Program link error: ${GLES20.glGetProgramInfoLog(prog)}")
            GLES20.glDeleteProgram(prog)
            return 0
        }
        GLES20.glDeleteShader(vShader)
        GLES20.glDeleteShader(fShader)
        return prog
    }

    private fun loadShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            Log.e(TAG, "Shader compile error: ${GLES20.glGetShaderInfoLog(shader)}")
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    companion object {
        private const val TAG = "GlShaderEngine"

        private val QUAD_VERTICES = floatArrayOf(
            -1f, -1f,
             1f, -1f,
            -1f,  1f,
             1f,  1f
        )

        private val QUAD_TEX_COORDS = floatArrayOf(
            0f, 0f,
            1f, 0f,
            0f, 1f,
            1f, 1f
        )

        private const val VERTEX_SHADER = """
            attribute vec2 aPosition;
            attribute vec2 aTexCoord;
            uniform mat4 uTexMatrix;
            varying vec2 vRawUv;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = vec4(aPosition, 0.0, 1.0);
                vRawUv = aTexCoord;
                vec4 transformed = uTexMatrix * vec4(aTexCoord, 0.0, 1.0);
                vTexCoord = transformed.xy;
            }
        """

        private fun buildFragmentShader(isExternalOes: Boolean): String {
            val header = if (isExternalOes) {
                """
                #extension GL_OES_EGL_image_external : require
                precision mediump float;
                uniform samplerExternalOES uTexture;
                """
            } else {
                """
                precision mediump float;
                uniform sampler2D uTexture;
                """
            }

            return header + """
                varying vec2 vRawUv;
                varying vec2 vTexCoord;
                uniform mat4 uTexMatrix;

                uniform mat3 uColorMatrix;
                uniform float uWarmth;
                uniform float uTint;
                uniform float uContrast;
                uniform float uSaturation;
                uniform float uFade;
                uniform float uFilterIntensity;

                uniform float uGrain;
                uniform float uVignette;
                uniform float uGlow;
                uniform float uBloom;
                uniform float uLightLeak;
                uniform float uLensFlare;
                uniform float uSoftFocus;
                uniform float uChromatic;
                uniform float uShadows;
                uniform float uMidtones;
                uniform float uHighlights;

                uniform float uBeautyEnabled;
                uniform float uSkinSmooth;
                uniform float uSkinTone;
                uniform float uFaceLight;
                uniform float uStudioLight;
                uniform float uEyeTeethPop;
                uniform float uLipstick;
                uniform float uHairColor;
                uniform float uHairHue;
                uniform float uFaceSlim;

                uniform float uPortraitBlur;
                uniform vec2 uFaceCenter;
                uniform float uFaceRadius;
                uniform float uHasFace;
                uniform float uHorLockRad;
                uniform float uTime;
                uniform vec2 uTexelSize;
                uniform float uMirror;

                float hash12(vec2 p) {
                    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
                    p3 += dot(p3, p3.yzx + 33.33);
                    return fract((p3.x + p3.y) * p3.z);
                }

                vec2 transformUv(vec2 rawUv) {
                    // Apply CameraX sensor/display transform first. Mirroring and horizon
                    // correction must happen in output-screen coordinates, not sensor space.
                    vec2 uv = (uTexMatrix * vec4(rawUv, 0.0, 1.0)).xy;
                    if (uMirror > 0.5) {
                        uv.x = 1.0 - uv.x;
                    }
                    if (abs(uHorLockRad) > 0.005) {
                        vec2 centered = uv - vec2(0.5);
                        float c = cos(uHorLockRad);
                        float s = sin(uHorLockRad);
                        vec2 rot = vec2(centered.x * c - centered.y * s, centered.x * s + centered.y * c);
                        uv = rot * 0.84 + vec2(0.5);
                    }
                    if (uFaceSlim > 0.01 && uHasFace > 0.5) {
                        vec2 d = uv - uFaceCenter;
                        float dist = length(d);
                        if (dist < uFaceRadius * 1.15 && dist > 0.001) {
                            float falloff = 1.0 - smoothstep(0.0, uFaceRadius * 1.15, dist);
                            uv.x -= (d.x) * falloff * uFaceSlim * 0.085;
                        }
                    }
                    return clamp(uv, 0.001, 0.999);
                }

                void main() {
                    vec2 baseUv = transformUv(vRawUv);
                    vec3 col = texture2D(uTexture, baseUv).rgb;

                    // Chromatic aberration
                    if (uChromatic > 0.01) {
                        vec2 dir = (vRawUv - vec2(0.5)) * uChromatic * 0.014;
                        float r = texture2D(uTexture, transformUv(vRawUv + dir)).r;
                        float b = texture2D(uTexture, transformUv(vRawUv - dir)).b;
                        col = vec3(r, col.g, b);
                    }

                    // Soft Focus / Portrait Bokeh / Skin Smoothing sampling
                    float distToFace = length((vRawUv - uFaceCenter) * vec2(1.0, 1.25));
                    float needBlur = max(uSoftFocus, uPortraitBlur);
                    if (needBlur > 0.01 || uSkinSmooth > 0.01) {
                        vec2 stepUv = uTexelSize * (2.5 + needBlur * 7.5);
                        vec3 blurCol = (
                            texture2D(uTexture, clamp(baseUv + vec2(stepUv.x, 0.0), 0.001, 0.999)).rgb +
                            texture2D(uTexture, clamp(baseUv - vec2(stepUv.x, 0.0), 0.001, 0.999)).rgb +
                            texture2D(uTexture, clamp(baseUv + vec2(0.0, stepUv.y), 0.001, 0.999)).rgb +
                            texture2D(uTexture, clamp(baseUv - vec2(0.0, stepUv.y), 0.001, 0.999)).rgb
                        ) * 0.25;

                        if (uPortraitBlur > 0.01) {
                            float mask = smoothstep(uFaceRadius * 0.85, uFaceRadius * 1.7, distToFace);
                            col = mix(col, blurCol, mask * uPortraitBlur * 0.88);
                        }
                        if (uSoftFocus > 0.01) {
                            col = mix(col, blurCol, uSoftFocus * 0.45);
                        }
                        if (uSkinSmooth > 0.01) {
                            float isSkin = step(col.g, col.r + 0.04) * step(col.b, col.r) *
                                smoothstep(0.02, 0.18, col.r - min(col.g, col.b));
                            float edgeKeep = 1.0 - smoothstep(0.04, 0.18, length(col - blurCol));
                            float faceArea = uHasFace > 0.5 ? (1.0 - smoothstep(uFaceRadius * 0.6, uFaceRadius * 1.35, distToFace)) : 0.7;
                            col = mix(col, blurCol, clamp(uSkinSmooth * 0.55 * isSkin * edgeKeep * faceArea, 0.0, 0.72));
                        }
                    }

                    // Beauty enhancements
                    if (uBeautyEnabled > 0.5) {
                        float faceMask = uHasFace > 0.5 ? (1.0 - smoothstep(uFaceRadius * 0.4, uFaceRadius * 1.3, distToFace)) : 0.5;
                        col.r += uSkinTone * 0.08 * faceMask;
                        col.b -= uSkinTone * 0.06 * faceMask;
                        if (uFaceLight > 0.01 || uStudioLight > 0.01) {
                            float lift = (uFaceLight * 0.16 + uStudioLight * 0.12) * faceMask;
                            col = clamp(col + vec3(lift, lift * 0.96, lift * 0.90), 0.0, 1.0);
                        }
                        if (uEyeTeethPop > 0.01) {
                            float lum = dot(col, vec3(0.299, 0.587, 0.114));
                            float hi = smoothstep(0.62, 0.95, lum);
                            col = mix(col, col * 1.09, hi * uEyeTeethPop * faceMask);
                        }
                        if (uLipstick > 0.01 && uHasFace > 0.5) {
                            vec2 lipPos = uFaceCenter + vec2(0.0, uFaceRadius * 0.34);
                            float lipMask = 1.0 - smoothstep(uFaceRadius * 0.06, uFaceRadius * 0.22, length(vRawUv - lipPos));
                            float redBias = smoothstep(0.04, 0.2, col.r - col.g);
                            col = mix(col, vec3(col.r * 1.16, col.g * 0.78, col.b * 0.86), lipMask * redBias * uLipstick * 0.65);
                        }
                        if (uHairColor > 0.01 && uHasFace > 0.5) {
                            vec2 crownPos = uFaceCenter - vec2(0.0, uFaceRadius * 0.68);
                            float crownMask = 1.0 - smoothstep(uFaceRadius * 0.15, uFaceRadius * 0.7, length(vRawUv - crownPos));
                            float darkMask = 1.0 - smoothstep(0.08, 0.42, dot(col, vec3(0.333)));
                            vec3 dye = vec3(
                                0.5 + 0.5 * cos(6.2831 * (uHairHue + 0.0)),
                                0.5 + 0.5 * cos(6.2831 * (uHairHue + 0.33)),
                                0.5 + 0.5 * cos(6.2831 * (uHairHue + 0.67))
                            );
                            col = mix(col, col * (0.55 + dye * 0.9), crownMask * darkMask * uHairColor * 0.65);
                        }
                    }

                    // 3-Way Color Grading (Shadows / Midtones / Highlights)
                    float luma = dot(col, vec3(0.299, 0.587, 0.114));
                    float shadowWeight = 1.0 - smoothstep(0.0, 0.45, luma);
                    float highlightWeight = smoothstep(0.55, 1.0, luma);
                    float midWeight = max(0.0, 1.0 - shadowWeight - highlightWeight);
                    col += vec3(uShadows * 0.18 * shadowWeight + uMidtones * 0.15 * midWeight + uHighlights * 0.18 * highlightWeight);
                    col = clamp(col, 0.0, 1.0);

                    // Filter Color Matrix & Grading
                    vec3 filtered = clamp(uColorMatrix * col, 0.0, 1.0);
                    filtered.r = clamp(filtered.r + uWarmth * 0.16, 0.0, 1.0);
                    filtered.b = clamp(filtered.b - uWarmth * 0.14, 0.0, 1.0);
                    filtered.g = clamp(filtered.g - uTint * 0.12, 0.0, 1.0);

                    // Contrast
                    filtered = clamp((filtered - 0.5) * uContrast + 0.5, 0.0, 1.0);

                    // Saturation
                    float fLuma = dot(filtered, vec3(0.299, 0.587, 0.114));
                    filtered = clamp(mix(vec3(fLuma), filtered, uSaturation), 0.0, 1.0);

                    // Matte fade lift
                    filtered = clamp(filtered * (1.0 - uFade * 0.25) + vec3(uFade * 0.14), 0.0, 1.0);

                    // Blend with filter intensity
                    col = mix(col, filtered, uFilterIntensity);

                    // Glow & Bloom
                    if (uGlow > 0.01 || uBloom > 0.01) {
                        float bright = smoothstep(0.55, 1.0, dot(col, vec3(0.299, 0.587, 0.114)));
                        col = clamp(col + col * bright * (uGlow * 0.4 + uBloom * 0.55), 0.0, 1.0);
                    }

                    // Light Leak
                    if (uLightLeak > 0.01) {
                        float leakDist = length(vRawUv - vec2(0.08, 0.14));
                        float leak = exp(-leakDist * 2.6) * uLightLeak;
                        col = clamp(col + vec3(1.0, 0.42, 0.14) * leak * 0.65, 0.0, 1.0);
                    }

                    // Anamorphic Lens Flare
                    if (uLensFlare > 0.01) {
                        float streak = exp(-abs(vRawUv.y - 0.35) * 18.0) * exp(-abs(vRawUv.x - 0.5) * 1.4);
                        float orb = exp(-length(vRawUv - vec2(0.68, 0.62)) * 9.0);
                        col = clamp(col + vec3(0.95, 0.85, 1.0) * (streak * 0.45 + orb * 0.3) * uLensFlare, 0.0, 1.0);
                    }

                    // Vignette
                    if (uVignette > 0.01) {
                        float dist = length(vRawUv - vec2(0.5));
                        float vig = smoothstep(0.32, 0.82, dist);
                        col *= 1.0 - vig * uVignette * 0.78;
                    }

                    // Film Grain
                    if (uGrain > 0.01) {
                        float n = hash12(vRawUv * 600.0 + vec2(uTime * 17.0, uTime * 31.0)) - 0.5;
                        col = clamp(col + vec3(n * uGrain * 0.14), 0.0, 1.0);
                    }

                    gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
                }
            """
        }
    }
}
