# Nocturne 182 adaptive speech (candidate, not released)

181 was held after real Android 14 underrun: first 56.559s, 17.706s gap, whereas all 16 Android 15 scenarios passed. The first ED model extraction alone took 13.297s; the 421291049-byte model was copied on first use and on cache invalidation. Warm throughput varied with CPU load. Fixed 12s initial buffering cannot cover slow early fragments.

182 keeps every voice and background byte unchanged. Do not use quantitative speed improvements as proof of subjective voice quality.

- Store ONNX assets uncompressed and map signed embedded ED model directly via AssetFileDescriptor + direct ByteBuffer, zero 421MB file extraction. Imported legacy model path stays intact; only selected voice bank read. Same ORT graph optimization and weights.
- Track actual completed family WAV media duration and wall-clock generation time in playback (not UI samples or background chapter preparation), exclude first cold segment, roll over last three, isolate chapters/seek, avoid stale pace.
- Adaptive family start/resume watermark, retains ordinary narrator thresholds and short-book end-of-queue escape. Show real buffered seconds and target, explicit cancel and prepare-chapter option. Slow hardware may still require whole chapter preparation; do not change voice or tempo silently.
- Make explicit chapter preparation cancellable at render boundary.
- Validate identical all 217 asset entries (57 backgrounds, all six profiles), signature and APK update over actual published 178 (preserve book/settings sentinel); Android 14/15 native x86_64. Require mapped model and no duplicated extraction, no unexpected E+D fallback, all six actual playback and preview tests, chapter transition, cancel/restart and tiny-book tests. Strict first <=60s and stall <=2s, same gates as 181.
- No direct Chatterbox HD here. Physical ARM64 Moto G84 performance/thermal/battery and perception remain unverified.
- Measure release size and verify downloaded exact APK before delivery. If gates fail, do not publish.

References: [181 final gate](https://github.com/namelessamnesia/apphub/actions/runs/52634200793), [OrtEnvironment direct ByteBuffer](https://onnxruntime.ai/docs/api/java/ai/onnxruntime/OrtEnvironment.html).
