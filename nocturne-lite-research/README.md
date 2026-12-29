# Chatterbox Lite — Nosferatu pilot (2026-12-29)

**Status: experimental, not approved for release.** A second compact, independent offline TTS engine, not another voice-conversion pass, and not a replacement for direct Chatterbox HD. No other five speakers have been trained. No APK or voice weights are published on this research branch.

## Reproducible approach

- Teacher: actual Java ONNX Chatterbox direct runtime with NFKD Russian tokenizer normalization, original neutral sentences only. The pre-existing HD pipeline remains unchanged.
- Student: Piper 1.9.3 VITS, 22.05 kHz, single speaker. Warm-start official Russian Denis and Dmitri medium checkpoints from rhasspy/piper-checkpoints at b18a8fea65d1e6b6519648456cabeff5d76ab8de (their data cards CC0). Architecture and phoneme maps checked. Exact Sherpa-ONNX 1.13.8 runtime as in the Android reader; remove unused unsupported multi-codepoint diphthong tokens from Android token table.
- Training used 170 speaker/ASR-gated segments from user-provided speech (735.9 seconds) and 55 independently ASR-verified direct teacher clips (134.7 seconds), repeated 6x to emphasize teacher output. Total 500 weighted rows. The learner has only about 14.5 minutes of unique data; this is a CPU feasibility experiment, not a fully trained studio voice. No source recordings or selected transcripts in Git.
- The first all-trainable model drifted badly in words. Reverting encoder/duration weights and interpolating checkpoints reduced word errors but did not preserve the intended timbre. The strongest recipe freezes pretrained text encoder and duration model, adapts decoder/flow/posterior, and uses lower learning rates. Stages: 200 steps at 5e-5, 200 more at 7.5e-5, 200 more on expanded corpus at 3.5e-5. Manual GAN training uses two optimizer updates per batch.
- Holdouts: 8 neutral sentences h001–008 used for candidate comparison, 8 new neutral sentences h009–016 added later and never seen by training. Both Vosk-small-ru and local, independently decoded Whisper-small (Systran faster-whisper-small rev 536b0662742c02347bc0e980a01041f333bce120, int8 CPU) were used. Neither recognizer was prompted with expected words. WER is a proxy, not a stress or human-listening score. Speaker identity uses a six-centroid embedding classifier and cosine similarity on held-out original-speaker data.

## Measured results

| Candidate | Original 8 Vosk WER | Original 8 Whisper WER | Original 8 target cosine median | Fresh 8 Vosk WER | Fresh 8 Whisper WER |
| --- | ---: | ---: | ---: | ---: | ---: |
| Denis baseline | 27.0% | 12.7% | .187 | — | — |
| Direct Chatterbox HD | 14.3% | 15.9% | .691 | 6.9% | 12.1% |
| Student100 | 49.2% | — | .417 | — | — |
| Student200 | 63.5% | — | .422 | — | — |
| Restore text + duration | 28.6% | — | .435 | — | — |
| Blend student200 (60%) | 19.0% | 30.2% | .406 | — | — |
| Frozen200 | 17.5% | 27.0% | .435 | 12.1% | 13.8% |
| Frozen400 | 27.0% | 11.1% | .489 | 6.9% | 10.3% |
| Frozen600 | 22.2% | 14.3% | see combined below | 3.4% | 10.3% |

Final frozen600 across 16 holdouts: Vosk WER 13.2%, Whisper WER 12.4%, 11/16 exact Vosk and 6/16 exact Whisper. All 16 nearest to Nosferatu, but target cosine median .525, direct teacher per-phrase similarity .670, less than direct teacher's .676–.691 original-target medians. It is not proven indistinguishable, and speaker-nearest alone is not sufficient. Maximum outer quiet tail .12 s by frame RMS measurement. Raw Chatterbox teacher h012 produced a long quiet tail and omitted the reporting phrase in both ASRs: this is a useful separate regression to investigate with the app's actual SpeechPlan splitting, not proof the full reader itself does this.

Exact desktop Sherpa runtime, 2 CPU threads, final ONNX 63,516,050 bytes before metadata. Generated 16 held-outs, real-time factor median .0925, range .086–.177 (about 5.6–11.6 times faster than audio duration in this environment). Not a physical Android benchmark; battery, temperature, memory, sustained playback and Android integration are unverified. The alternate Dmitri transfer did not surpass this candidate (16 phrases Vosk 17.4%, Whisper 21.5%, speaker median .446).

## Hand-off and acceptance

The final private A/B sample is four identical original neutral phrases, HD then Lite (h010, h011, h014, h016), matched levels, no pitch correction. The user received it. Do not infer subjective approval from metrics.

Do not ship until real human listening confirms naturalness and acceptable voice identity, fresh independent tests do not show missing endings/words, and Android speed/memory/role switching/long reading work. Keep HD explicit, preserve existing engines, data, fonts, and 57 backgrounds; only extend to the remaining five after the Nosferatu gate clears. A meaningful next iteration needs substantially more clean, varied, correctly labeled teacher speech and training compute, not a pitch preset. Do not publish raw private source data, acoustic prompts beyond already separately authorized HD assets, selected transcripts, or unaccepted models.

Scripts in this directory are the research harness; they expect locally acquired model dependencies and authorized private training clips. They do not download private inputs or include them. No automatic release workflow is triggered by this branch.
