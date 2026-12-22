# Topaz Mobile AI — Android Video Enhancer

Native Android video enhancement studio built with **Kotlin**, **Jetpack Compose (Material 3)**, **MVVM**, **Room**, **DataStore**, **Media3 ExoPlayer**, **WorkManager**, **MediaCodec / MediaExtractor / MediaMuxer**, and an **OpenGL ES 2.0 / EGL14** GPU shader pipeline.

- **Minimum Android Version:** Android 8.0 (API 26)
- **Permissions:** Zero broad storage permissions (`ACTION_OPEN_DOCUMENT` & `ACTION_CREATE_DOCUMENT` via Storage Access Framework).

## What Actually Runs On-Device Today

1. **Video Import & Stream Inspection (`VideoMetadataExtractor`)**: Reads MP4, MOV, MKV, and AVI containers supported by the device decoder; extracts resolution, rotation, FPS, duration, file size, video/audio codecs, and cached thumbnail.
2. **Hardware GPU Enhancement Pipeline (`MediaCodecVideoProcessor` + `OpenGlEnhancementPipeline`)**:
   - Zero-copy frame-by-frame decode (`MediaCodec` decoder -> `SurfaceTexture` -> GLSL fragment shader -> `MediaCodec` encoder `InputSurface`).
   - **GLSL Enhancements (`GlShaderPrograms`)**:
     - Adaptive sharp upscaling (720p, 1080p, 1440p, 4K where hardware codec supports)
     - Edge-preserving bilateral-style denoising
     - Halo-clamped unsharp-mask sharpening
     - YCbCr skin-tone clarity enhancement
     - Color grading (brightness, contrast, saturation, white balance)
   - **Frame-Rate Conversion**: Cadence-matched presentation timestamps (24→30, 30→60 fps).
   - **Lossless Audio Passthrough**: Original audio stream is muxed directly without re-encoding for exact A/V sync.
3. **Background Export (`VideoProcessingWorker`)**: Runs via `WorkManager` with `dataSync` foreground notification, live measured FPS/ETA/frame progress, cancellation, and Room persistence.
4. **Before / After Comparison (`BeforeAfterVideoComparator`)**: Synchronized dual `Media3 ExoPlayer` playback with a draggable split divider.
5. **Hardware & Thermal Telemetry (`DeviceCapabilities`)**: Reads live free RAM, codec 4K/1440p support, battery level, and `PowerManager` thermal status.

## Integrating Custom Neural AI Models (LiteRT / TFLite / ONNX)

No unbundled neural network weights are claimed to be running by default. You can validate and import `.tflite` (`TFL3` FlatBuffer header) or `.onnx` files in **Settings → AI Model Manager**.

To wire real neural super-resolution or optical-flow inference into the pipeline:

1. Add the runtime dependency in `app/build.gradle.kts`:
   - LiteRT / TFLite: `implementation("com.google.ai.edge.litert:litert:1.x.x")` + GPU delegate
   - OR ONNX Runtime Mobile: `implementation("com.microsoft.onnxruntime:onnxruntime-android:1.x.x")`
2. Export compatible FP16 models:
   - Upscaling: `Real-ESRGAN-x2plus` or `ESRGAN-lite`
   - Low-light denoise: `Zero-DCE` or `NAFNet-lite`
   - Frame interpolation: `RIFE-lite`
3. In `MediaCodecVideoProcessor`, route decoded frames through an offscreen `ImageReader` / `ByteBuffer` into your model `Interpreter` (with GPU/NNAPI delegate), then upload the enhanced output frame back into the encoder's EGL surface before calling `eglSwapBuffers`.

## Optional Cloud GPU Server Contract

Configure an HTTPS base URL in **Settings → Cloud GPU Processing**. `CloudAiClient` enforces HTTPS and never simulates fake uploads.

Expected endpoints:
- `GET {baseUrl}/health` -> HTTP `200 OK`
- `POST {baseUrl}/v1/enhance` -> multipart (`video`, `config_json`) -> `{"job_id": "..."}`
- `GET {baseUrl}/v1/jobs/{jobId}` -> `{"status": "processing|completed|failed", "progress": 0..100}`
- `GET {baseUrl}/v1/jobs/{jobId}/download` -> MP4 stream

## Build Instructions

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```
