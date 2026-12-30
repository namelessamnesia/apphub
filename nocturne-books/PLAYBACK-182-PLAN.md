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

## First 182 gate

Run [52643026016](https://github.com/namelessamnesia/apphub/actions/runs/52643026016), SHA256 ce6ffb3cda8a5e8f44249fdc0af3ea24ab738ccbed0c29c7cd78713060195ecb. Build/signature/assets and JVM tests passed. Direct APK mapping 0 ms, cold model open 1.1–3.6s, PSS at open around 1.2 GiB; no second disk copy. API35 actual 16/16 tests passed (Choni 1.5x 13.632s, no stall; short 2.855s). API34 first book unexpectedly became STATE_IDLE with playWhenReady=true, no player error and zero completed render calls after opening ED; remained idle through 300s, while all three preview/cancel/short tests passed (7.548s, 6.167s, 3.149s). Not the prior 17s underrun. Publish skipped.

The Media3 controller previously called prepare only when loading a different book, then play on an idle same-book player could do nothing. Add explicit same-book idle prepare, one bounded retry for a still-active explicit initial play request (no retry after app pause, MediaSession STOP, explicit invalidation, error, or successful start); log actual state and interrupted resolver failures, retain the original <=60s/<=2s gate. Add an Android 14 test injecting the observed engine-only idle state during initial buffering, requiring same selected voice resume and actual E+D calls; verify pause prevents reactivation. No claim of root cause of the interrupted load until diagnosed by logs. 

## Second gate and bounded startup reserve

[52646797467](https://github.com/namelessamnesia/apphub/actions/runs/52646797467), code 43084affcd234a03d14c5daf7d9400aceda856bd, API34: actual initial playback 60.625s (strict 60s gate FAIL), 0ms subsequent stall, 10 periods and next chapter, correct 15 ED calls. Preview 8.176s, cancellation/restart 6.706s, tiny book 3.364s; injected idle recovery successfully re-prepared and played same narrator within 13.521s, pause respected. The slow first two renders (26.164s, 14.802s) and third (7.999s) showed CPU load easing afterward; the fixed upper adaptive target 24s waited for a sixth/seventh segment despite 18.944s prepared at ~53.5s. No user-supplied physical-device measurements.

Make the *production* adaptive startup budget-aware: capacity up to 24s initially, reduced gradually to 18s after 45s of real synthesis wait, without reducing the normal 12s watermark or recovery thresholds, changing speed or substituting voices. Replay the observed arrival/duration trace in JVM tests and require the unchanged actual Android <=60s/<=2s gate. Slower processors that cannot sustain real time still need prepared-chapter mode; do not promise impossible instant unlimited synthesis.

## Third gate: actual cold cancellation versus injected idle test

Run [52649359388](https://github.com/namelessamnesia/apphub/actions/runs/52649359388), exact APK SHA a8d9504531e1b67249f4d1b5ab8b74d3864eda36402dbc61345142851526a413, all 217 asset CRC/size checks, signature and JVM checks passed. API35 16/16 real scenarios passed, Choni 1.5x first18.071s/no gap. API34 real cold start changed BUFFERING→IDLE after 2.925s, loader observed interruption, actual player playWhenReady=true and playerError=null, zero ED calls through 300s. The injected idle scenario did recover (12.305s), and preview7.561s, cancel6.479s, short3.372s all passed. Publish skipped.

This exposes a concrete flaw in the newly added watchdog: it could silently return at its first poll on stale asynchronously synchronized MediaController state (or lack of current player/item). Recovery must use the authoritative local engine, wait briefly for initial engine intent to arrive, respect explicit cancellation and STOP, and log why a watch is cancelled rather than silently abandon it. The next candidate fixes that race without lowering any actual release gates. Stop if genuine real startup/throughput still fails; do not publish unverified or repeat blind runs.
