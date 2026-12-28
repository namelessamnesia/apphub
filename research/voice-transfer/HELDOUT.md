# Held-out Russian phrases: contextual retrieval and factorized transport

Desktop, offline only. No app code or APK defaults changed. Keep the current build 174 and its opt-in options. These are new test prompts, not the recordings used for reference conditioning. This is a small comparative screening experiment, not a listening test.

## Reproduction

Use the existing setup in README.md, and install local `kaldi-native-fbank` for the offline CAM++ evaluator. Use the same private six-slot pack, screened reference bank and held-out anchors as before. The two last accepted reference windows per narrator are excluded from retrieval; because the anchors share recording conditions and may overlap original profile data, this is not independent real-world identity validation.

```sh
python extra.py
python render_baseline.py
python adaptive.py
python mapping.py
python evaluate_held.py
```

No recordings, weights, model outputs, embeddings or profile vectors are checked into Git. All output remains local. `offline_cam.py` uses local PyTorch operators and the existing CAM++ checkpoint; its scores were validated against the six saved anchor vectors (cosine > 0.999).

Three new manually stressed, neutral Russian prompts per narrator (18 utterances, 150 expected words) include a question ending in a fricative, a sentence with mixed consonants, and a long sentence ending in a consonant. Every method receives the same Silero waveform for that narrator and prompt. A is the whole-utterance desktop OpenVoice approximation with consonant recovery, not the exact Android path. B is standard kNN-VC. D adds contextual retrieval and dynamic protection of phonetic transitions, relative pitch, voicing and envelope. E experimentally adapts the [factorized optimal transport](https://www.isca-archive.org/interspeech_2025/lobashev25_interspeech.html) idea to WavLM features with shrinkage, contextual retrieval mixing and source envelope; this is our own simplified implementation, not a reproduction of the paper's reported scores. B follows [kNN-VC](https://arxiv.org/abs/2305.18975). Feature transforms for E fit only the three preceding source calibration prompts and reference bank, not the three new source prompts.

| Method | Median relative F0 deviation (semitones) ↓ | Voicing disagreement ↓ | Final active 120 ms spectral-band deviation (dB) ↓ | Word edits / 150 ↓ | Last-word errors / 18 ↓ | CAM++ nearest target ↑ | Mean target cosine ↑ | Median duration drift (ms) ↓ |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| S (Silero) | 0 | 0% | 0 | 18 | 0 | — | — | 0 |
| A (OpenVoice) | 0.514 | 7.11% | 5.290 | 15 | 1 | 4/6 | 0.474 | 0 |
| B (kNN-VC) | 1.286 | 10.38% | 3.262 | 19 | 1 | 6/6 | 0.762 | 10.02 |
| D (contextual/adaptive) | 0.590 | 5.69% | 1.463 | 17 | 0 | 6/6 | 0.550 | 0 |
| E (factorized transport) | 0.795 | 9.62% | 2.791 | 13 | 0 | 6/6 | 0.648 | 0 |

F0 residual is median absolute semitone difference after subtracting median register shift, on jointly voiced frames. Voicing is evaluated over the common frame span. Tail-band deviation measures one spectral ratio relative to the input, not the correctness of individual phonemes. The small Vosk Russian recognizer makes some errors even on source Silero; edits are not proof of mispronunciation. Speaker scoring uses concatenated new prompts against reserved reference windows; top target and cosine are a similarity proxy, not confirmed identity.

## Decision

Neither alternative dominates the existing app. D best protects F0/voicing and tail band among retrieval variants; E has the fewest recognition errors in this specific evaluation and retains stronger target cosine than D. Both avoid the one last-word recognition error found in A and B. B has strongest speaker cosine but worse timing/prosody and recognition. Do not select per-narrator parameters from these three test prompts or claim significance for a two-word difference. Prefer E as next balanced candidate and D as an articulation/prosody comparator, then evaluate on new independent prompts and recordings, preferably with phoneme-level alignment and a second ASR model. The 421 MB estimated partial encoder/vocoder payload, extra retrieval bank, and untested ARM speed/memory remain blockers before integrating kNN-VC; measure real Android throughput and battery before shipping. No listening verification or Android execution of D/E here.
