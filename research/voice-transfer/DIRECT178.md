# Direct Russian speech test against Nocturne 178

Evidence from private local tests after [TIMBRE178](https://github.com/namelessamnesia/apphub/blob/2c725064128e34696771fc7f9f7a5f8cc4684673/nocturne-qa/TIMBRE178.md). This is research, not an APK replacement. The user specifically identified Breakman, Kaufman and Nosferatu as too much like Aidar. Build 178 offers enhanced timbre transfer, but it does not remove the source actor's prosody. Direct TTS is tested independently.

## Chatterbox, 2026-12-29

Local [Chatterbox Multilingual](https://github.com/resemble-ai/chatterbox) via [ONNX community export](https://huggingface.co/onnx-community/chatterbox-multilingual-ONNX), q4 autoregressive LM, FP32 speech encoder and decoder, ONNX Runtime 1.22.0, Russian language token. Six seconds of audio selected for each reference using both independent speaker-embedding matching and voiced-frame screening, no network transfer of personal recordings. Same 6-second reference used for two phrases, same held-out speaker-embedding centre as TIMBRE178. Independent windows of the same source files only; possible mixed speakers/background noise remains. This does not prove identity or naturalness.

Neutral prompts: «После дождя мы вышли на крыльцо и увидели свет.» and «Почему ты решил, что поезд ушёл?» (Chatterbox input uses "ушел" after a failure with ё). RMS-match converted and direct samples for listening; 24 kHz in direct export. Vosk Russian small 0.22 ASR, CAMPPlus zh/en independent cloning similarity (cosine, not a probability or percent).

| Profile | Phrase 1 178 | Phrase 1 Chatterbox | Phrase 2 178 | Phrase 2 Chatterbox |
|---|---:|---:|---:|---:|
| Nosferatu | .626 | .671 | .657 | .540 |
| Breakman | .558 | .678 | .542 | .626 |
| Kaufman | .777 | .753 | .728 | .779 |
| Чонишвили | .564 | .764 | .627 | .788 |
| Терновский | .544 | .793 | .612 | .795 |
| Кузнецов | .533 | .745 | .549 | .686 |
| Mean | | | .610 (both phrases) | .718 (both phrases) |

10/12 similarity scores improved. All outputs recognized as target speaker among six centres by nearest cosine. Vosk output matches the expected words in 12/12 direct samples; four of six 178 questions recognized «почему-то» rather than «почему ты». This is an ASR flag, not established listening feedback. Nosferatu's question worsened. Do not claim all voices match the originals.

RTF (synthesis time/audio duration) on this CPU unsuitable for real-time: 18.9–24.85 seconds per 2.44–4.08 seconds of output. A separate 6-thread run for Nosferatu phrase 1: 2.96 s audio, encode 2.54 s, autoregressive tokens 5.46 s, conditional decoder 15.78 s, total 23.8 s, peak RSS about 2.4 GB. Increasing from 3 to 6 threads did not help that sample. Decoder bottleneck, not just language-model quantization. Model files ~1.5 GB before temporary merged graph. No actual Android integration or performance validation.

## Next decision

Test official OmniVoice with reference transcript and audio, same two prompts, same holdout centres and measured latency. Avoid treating community ONNX export's cloning demo as authoritative: check that reference audio region is marked as audio and that reference text and correct bidirectional diffusion attention are applied. If direct model passes, investigate an actual Android-compatible runtime, precomputed prompt codes and realistic ARM measurement before shipping. Do not upload references, reference transcripts or newly trained voice data. Do not replace the stable playback backend based solely on speaker similarity.
