# APK 179 verification handoff, 2026-12-29 12:04 UTC

User chose Chatterbox after listening to matched comparisons. He requested all six family voices and a complete public GitHub APK, and explicitly approved public exact acoustic profiles after being informed that the extracted prompt codes can expose parts of reference speech. Do not publish original MP3 files or transcripts.

- Source: [research/chatterbox-family](https://github.com/namelessamnesia/apphub/tree/research/chatterbox-family), code f45239ba48a27a726884c682f7af7fdf549aab69, actual six profiles 61b10152bc00576036b733fdd116298dc7eab0eb, build a048282706cf3b38c994e7a3c589c62888a12d50.
- Full build/test/publish [run 52516573686](https://github.com/namelessamnesia/apphub/actions/runs/52516573686); parallel compilation [run 52516573569](https://github.com/namelessamnesia/apphub/actions/runs/52516573569). Earlier preflight 52516113688 failed only because it lacked font generation; full and new preflight both include fonts.sh.
- Signed release target `nocturne-books-179-chatterbox/Nocturne-Books-179.apk`; only publish after device job succeeds. Do not send this link until verified.
- Original profiles used to match the samples user heard, not weaker synthetic-neutral conditioning. Six 233152-byte NCB1 prompt tensors omit source MP3 and transcript. Decoder int8 MatMul/Gemm, ORT format, desktop ORT 1.22.0, local decoder SHA-256 1cfa8cd874b84d3a70c855702cab6c2ff5fb24880b67248e694650a3484d1e8b; actual CI compilation may serialize different storage bytes, check manifest. Preserve previous assets (57 backgrounds and E+D) and signature.

## Actual Java engine test

Exact Java tokenizer (12 neutral RU/EN parity cases) and Kotlin-integrated ChatterCore API run with JVM ONNX Runtime version 1.22.0. Six separate original reference conditioning prompts, identical Russian sentence, no Silero, q4 LM, int8 ORT decoder. All six waveforms finite/non-silent and Vosk matched all expected words; nearest of six holdout speaker centres matched correct slot.

| Voice | embedding cosine | audio sec | wall sec |
|---|---:|---:|---:|
| Nosferatu | .632 | 2.96 | 152.65 (cold decoder) |
| breakman russia | .671 | 3.32 | 16.39 |
| kaufman666 | .798 | 2.92 | 15.15 |
| Чонишвили | .807 | 3.32 | 14.21 |
| Терновский | .794 | 3.00 | 16.85 |
| Кузнецов | .762 | 3.12 | 16.11 |

Faster decoder than FP32 in matched-input check, but still nowhere near real-time. No physical phone validation or claim of full indistinguishability. Direct mode fails visibly on error, can be toggled to the old mode; chapter preparation exists. Playback/UI and Android installation/role-switch checks pending. User does not want another misleading build or a silent Aidar fallback.

Neutral-speech-derived prompts avoided original text but reduced identity score in key cases (Nosferatu .629, Kaufman .710); user chose exact original acoustic codes. No private source media in Git.
