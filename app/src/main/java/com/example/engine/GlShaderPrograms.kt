package com.example.engine

/**
 * GLSL ES 2.0 shaders powering the hardware-accelerated video enhancement pipeline.
 *
 * Runs directly on the Android GPU between MediaCodec Decoder SurfaceTexture and
 * MediaCodec Encoder InputSurface, enabling zero-copy frame-by-frame processing
 * without loading full videos into RAM.
 */
object GlShaderPrograms {

    const val VERTEX_SHADER = """
        uniform mat4 uMVPMatrix;
        uniform mat4 uSTMatrix;
        attribute vec4 aPosition;
        attribute vec4 aTextureCoord;
        varying vec2 vTextureCoord;

        void main() {
            gl_Position = uMVPMatrix * aPosition;
            vTextureCoord = (uSTMatrix * aTextureCoord).xy;
        }
    """

    const val FRAGMENT_ENHANCE_SHADER = """
        #extension GL_OES_EGL_image_external : require
        precision mediump float;

        varying vec2 vTextureCoord;
        uniform samplerExternalOES sTexture;

        uniform vec2 uTexelSize;
        uniform float uDenoise;         // 0.0 .. 1.0
        uniform float uSharpen;         // 0.0 .. 1.0
        uniform float uFaceEnhance;     // 0.0 .. 1.0
        uniform float uBrightness;      // -0.5 .. +0.5
        uniform float uContrast;        // 0.5 .. 1.6
        uniform float uSaturation;      // 0.0 .. 1.8
        uniform float uWhiteBalance;    // -0.5 (cool) .. +0.5 (warm)
        uniform float uUpscaleBoost;    // 0.0 .. 1.0 (subtle detail preservation when upscaling)

        float luma(vec3 c) {
            return dot(c, vec3(0.299, 0.587, 0.114));
        }

        // Approximate YCbCr skin-tone mask for natural face clarity & toning
        float skinMask(vec3 rgb) {
            float cb = -0.168736 * rgb.r - 0.331264 * rgb.g + 0.5 * rgb.b + 0.5;
            float cr =  0.5 * rgb.r - 0.418688 * rgb.g - 0.081312 * rgb.b + 0.5;
            float cbDist = (cb - 0.42) / 0.11;
            float crDist = (cr - 0.57) / 0.10;
            float d = cbDist * cbDist + crDist * crDist;
            return clamp(1.0 - smoothstep(0.6, 2.2, d), 0.0, 1.0);
        }

        void main() {
            vec2 uv = vTextureCoord;
            vec3 center = texture2D(sTexture, uv).rgb;
            vec3 working = center;

            // Sample 8-neighbor cross & diagonal taps (used for denoise, sharpen & upscale clarity)
            vec3 n  = texture2D(sTexture, uv + vec2(0.0, -uTexelSize.y)).rgb;
            vec3 s  = texture2D(sTexture, uv + vec2(0.0,  uTexelSize.y)).rgb;
            vec3 e  = texture2D(sTexture, uv + vec2( uTexelSize.x, 0.0)).rgb;
            vec3 w  = texture2D(sTexture, uv + vec2(-uTexelSize.x, 0.0)).rgb;
            vec3 ne = texture2D(sTexture, uv + vec2( uTexelSize.x, -uTexelSize.y)).rgb;
            vec3 nw = texture2D(sTexture, uv + vec2(-uTexelSize.x, -uTexelSize.y)).rgb;
            vec3 se = texture2D(sTexture, uv + vec2( uTexelSize.x,  uTexelSize.y)).rgb;
            vec3 sw = texture2D(sTexture, uv + vec2(-uTexelSize.x,  uTexelSize.y)).rgb;

            // 1. Edge-preserving bilateral-style denoising
            if (uDenoise > 0.01) {
                float centerL = luma(center);
                float sigma = 0.045 + uDenoise * 0.18;
                float invTwoSigmaSq = 1.0 / (2.0 * sigma * sigma);

                vec3 sum = center * 1.6;
                float wSum = 1.6;

                float dN  = luma(n)  - centerL; float wN  = exp(-(dN*dN) * invTwoSigmaSq);
                float dS  = luma(s)  - centerL; float wS  = exp(-(dS*dS) * invTwoSigmaSq);
                float dE  = luma(e)  - centerL; float wE  = exp(-(dE*dE) * invTwoSigmaSq);
                float dW  = luma(w)  - centerL; float wW  = exp(-(dW*dW) * invTwoSigmaSq);
                float dNE = luma(ne) - centerL; float wNE = 0.7 * exp(-(dNE*dNE) * invTwoSigmaSq);
                float dNW = luma(nw) - centerL; float wNW = 0.7 * exp(-(dNW*dNW) * invTwoSigmaSq);
                float dSE = luma(se) - centerL; float wSE = 0.7 * exp(-(dSE*dSE) * invTwoSigmaSq);
                float dSW = luma(sw) - centerL; float wSW = 0.7 * exp(-(dSW*dSW) * invTwoSigmaSq);

                sum += n*wN + s*wS + e*wE + w*wW + ne*wNE + nw*wNW + se*wSE + sw*wSW;
                wSum += wN + wS + wE + wW + wNE + wNW + wSE + wSW;
                vec3 denoised = sum / wSum;
                working = mix(working, denoised, clamp(uDenoise * 0.92, 0.0, 0.92));
            }

            // 2. Halo-clamped adaptive unsharp mask + upscale detail reconstruction
            float totalSharpen = clamp(uSharpen + uUpscaleBoost * 0.25, 0.0, 1.25);
            if (totalSharpen > 0.01) {
                vec3 blur = (n + s + e + w) * 0.16 + (ne + nw + se + sw) * 0.09;
                vec3 highFreq = working - blur;
                // Soft limiter to prevent ringing/halos on sharp edges
                vec3 clampedDetail = clamp(highFreq, vec3(-0.18), vec3(0.18));
                // Protect flat shadow areas from amplifying sensor grain
                float mask = smoothstep(0.015, 0.18, abs(luma(highFreq)));
                working = clamp(working + clampedDetail * (totalSharpen * 1.65 * (0.45 + 0.55 * mask)), 0.0, 1.0);
            }

            // 3. Natural skin-tone & facial detail enhancement
            if (uFaceEnhance > 0.01) {
                float faceW = skinMask(working) * uFaceEnhance;
                vec3 smoothBase = (working * 2.0 + n + s + e + w) / 6.0;
                // Gentle pore/noise smoothing combined with soft midtone lift
                vec3 refined = mix(working, smoothBase, 0.28 * faceW);
                vec3 lifted = pow(max(refined, vec3(0.0001)), vec3(1.0 - 0.12 * faceW));
                working = clamp(lifted, 0.0, 1.0);
            }

            // 4. White balance (warm/cool)
            if (abs(uWhiteBalance) > 0.005) {
                working.r = clamp(working.r + uWhiteBalance * 0.16, 0.0, 1.0);
                working.b = clamp(working.b - uWhiteBalance * 0.16, 0.0, 1.0);
            }

            // 5. Brightness & Contrast
            working = (working - 0.5) * uContrast + 0.5 + uBrightness;
            working = clamp(working, 0.0, 1.0);

            // 6. Saturation
            float gray = luma(working);
            working = mix(vec3(gray), working, uSaturation);
            working = clamp(working, 0.0, 1.0);

            gl_FragColor = vec4(working, 1.0);
        }
    """
}
