# Native Chatterbox Android trace — 2026-12-29

**Decision: no public APK release.** The direct Chatterbox path can now begin playback and switch the tested narrator on Android, but throughput is nowhere near the real-time audiobook requirement. Do not replace the existing release or enable this as the default. No physical-phone speed, thermal or battery claim is supported.

## Evidence

- Diagnostic commit: ed7396664b1c3a284fd68bd2a615f308de7eea9d.
- [Actions run 52542385755](https://github.com/namelessamnesia/apphub/actions/runs/52542385755), both APK and device jobs succeeded.
- [Device job](https://github.com/namelessamnesia/apphub/actions/runs/52542385755/job/162566408105): native x86_64 ABI (forced install and dumpsys confirmed), update sentinel preserved, actual reader tests chatterTrace and chatterSwitch both returned OK.
- Earlier ARM-translated device test [52536052445](https://github.com/namelessamnesia/apphub/actions/runs/52536052445) failed because a short phrase repeatedly exceeded the 180-token greedy codec budget; the player reopened the source without PCM.
- The corrected code retries once with deterministic sampling, the same Chatterbox model, reference and text, no forced ending or alternative speaker; repeated identical failures are cooled down. The previously failing slot 5 phrase reached 48 codec tokens on retry; both fragments generated PCM, then player entered READY/playing with narrator 20. Original switch test played narrators 20 and 18, also with actual PCM.
- Both tests assert playback start, not full passage completion or exact spoken words. This is a functional diagnostic milestone, not a naturalness, six-voice, or continuous-reading acceptance result.

## Native emulator timings (24 kHz PCM)

| Slot/segment | PCM samples | Raw audio duration | Wall render time |
| --- | ---: | ---: | ---: |
| 5 short retry, cold | 46080 | 1.92 s | 338.153 s |
| 5 next segment, warm | 31680 | 1.32 s | 51.019 s |
| 5 switch test, cold | 69120 | 2.88 s | 158.074 s |
| 5 switch test, warm | 40320 | 1.68 s | 65.802 s |
| 3 switch test, warm | 67200 | 2.80 s | 100.526 s |
| 3 switch test, warm | 44160 | 1.84 s | 69.253 s |

Warm results require about 36–39 seconds of computation per second of raw audio on this CI emulator. The first actual book playback waited approximately 389 seconds. These are emulator numbers, not a Moto G84 benchmark.

## Stage profile and optimization triage

Warm codec inference consumed 34.096, 48.026, 79.019 and 50.667 seconds, or roughly 67–79% of total render time (26–29 wall seconds per second of raw speech). Warm waveform inference consumed 16.922, 17.774, 21.507 and 18.583 seconds (8–13 wall seconds per second of speech). Even eliminating either stage entirely would leave the other far from real time on this emulator. The initial waveform session open took another 53–57 seconds; the unsuccessful greedy attempt took 201 seconds before its successful retry. Playback began around 0.08 seconds after combined PCM became available. Shorter chunks may improve first audio, but not sustained throughput.

The current model already uses Q4 LM weights, per-token KV reuse and INT8 waveform preparation. Do not repeat these as new optimization proposals. At 1.5× reading speed the target sustained real-time factor is below 0.667, with margin, rather than merely a faster start. Before another full APK build, use one short representative ARM64 device baseline (nonpersonal reference; separately measure warm codec/decoder, cold init, actual audio completion), then profile actual accelerator operator placement and compare CPU versus accelerator output. If no credible route near the target is available, retain HD research without claiming usable continuous reading.

## Next engineering gate

- Keep original direct Chatterbox as the high-quality reference; do not claim a converted or cached voice is direct Chatterbox.
- Find a genuinely faster decoder/model/backend or a distinct efficient voice model with comparable perceived speaker identity and pronunciation. Benchmark before multiplying training by six. The separate Piper/VITS pilot is documented on [research/chatterbox-lite](https://github.com/namelessamnesia/apphub/blob/research/chatterbox-lite/nocturne-lite-research/README.md); it was faster on desktop but did not meet identity/quality acceptance.
- Require complete retry-triggering phrase plus following fragment, no omitted ending or hidden fallback, bounded terminal error handling, and complete six-voice matched listening samples on final code.
- Measure sustained real-time processing, thermal/battery load and chapter throughput on representative ARM64 Android hardware before promoting the direct engine to normal reading. Preserve settings/books, all 57 backgrounds and the existing signed update path.
