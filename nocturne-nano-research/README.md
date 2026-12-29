# Alternative offline TTS: Nosferatu pilot — 2026-12-29

**Release gate failed.** No APK, no production changes, no expansion to the five other profiles. Keep direct Chatterbox HD and prior Lite results unchanged.

## Test setup

- Official [MOSS-TTS-Nano](https://github.com/OpenMOSS/MOSS-TTS-Nano), code rev dc75ef90620157bc73cd2950614c79b4eba3ee01; official [ONNX TTS weights](https://huggingface.co/OpenMOSS-Team/MOSS-TTS-Nano-100M-ONNX) rev 1a901c370ea95b087bb36ed0b6e227c51c9801ef and [audio codec](https://huggingface.co/OpenMOSS-Team/MOSS-Audio-Tokenizer-Nano-ONNX) rev ceff0d0749bfb3fa2d61149794ec6feef0d1e1ae. Local download used approximately 728 MiB. CPU-only ONNX runtime, official inference, loader patched solely to replace PyTorch audio I/O with scipy. Original model graphs untouched.
- Input was the prior **synthetic Chatterbox HD** comparison, not raw speech from the original narrator. Two clean synthetic HD phrases concatenated to 5 s served as reference. Two other HD phrases were held out from the prompt and matched verbatim. Controls used a single contiguous synthetic HD phrase (~2.9s) and longer earlier synthetic Nosferatu sample (~6s). Same neutral test sentences, plus long sentence, ё/й, question, and dialogue/ending. No private audio, prompt codes or transcripts from source recordings committed.
- Desktop Intel Xeon Platinum 8573C cloud CPU, 2 threads baseline and 4 threads control. Warm times exclude prompt encoding/model load; 2-thread initialization 8.68 s, prompt encode 1.40 s. Voice reference reused for all requests within each set.
- Independent Vosk-small-ru 0.22 transcription, unconstrained by expected words. Normalized WER ignores punctuation, case and ё/е as spellings. Speaker cosine measured using CAMPPlus 16k-common on held-out synthetic HD conditioning; not directly comparable to prior six-centroid source-speaker metrics. ASR and embeddings do not establish stress or human preference.

## Measured results

| Mode | CPU threads | N | Median RTF (range) | WER | Exact utterances | Median cosine vs synthetic HD prompt |
| --- | ---: | ---: | --- | ---: | ---: | ---: |
| Fixed, 5s synthetic HD | 2 | 8 | 3.927 (2.796–4.840) | 37.1% | 1/8 | .631 |
| Full, 5s synthetic HD | 2 | 3 | 7.386 (5.853–10.953) | 92.3% | 1/3 | .525 |
| Fixed, single contiguous HD | 4 | 4 | 2.138 (1.971–2.226) | 56.0% | 0/4 | .586 |
| Fixed, longer older synthetic voice | 4 | 4 | 2.285 (1.827–3.592) | 20.0% | 1/4 | .322 |

N=19 actual waveforms. Full mode terminated as an experiment after 3 because of excessive repeat/latency; 16.32 s output for the same question that fixed mode rendered in 3.28 s. The fixed-mode long sentence contained several clear ASR word substitutions; the controls did not solve the trade-off. The strongest pronunciation control still required ~2.3s of compute per second of speech and lost much of the voice resemblance. The two baseline held-out HD segments had cosine .693 and .792 to the synthetic conditioning; the corresponding old Lite segments .634 and .495. Matched MOSS fixed segments .699 and .614, but both had wrong words/repetitions in Vosk. Human listening still needed; speed and word errors already rule out current release.

No physical Android test, battery or sustained throughput claim. At 1.5× gapless reading target RTF <0.667 with headroom; these desktop results fail even at 1×. Quantizing this model before solving pronunciation would not be a justified release path. No full app integration attempted.

## Additional candidate

[GenVoice xVibePocketTTS](https://github.com/GenVoice/xVibePocketTTS), source rev d067e35829dd8fe049c63e26e20b98e8e9ff87a7, CPU PyTorch 2.8.0, Pocket TTS 3.0.2, runtime installation succeeded. The exact model/tokenizer fetch from Hugging Face was blocked by network policy; no weights acquired, no inference output, no performance/quality conclusion. Do not label this candidate as failed synthesis or passed. Check weight/data licenses before redistribution. The prepared harness evaluates plain and explicit stress variants once model access is authorized and available.

## Reproduction

Place this folder and authorized private reference WAVs in a dedicated workspace. Clone pinned upstream MOSS repo under `moss/` and apply `moss-loader.patch`. Download exact versions of the official ONNX exports into their named directories beneath `moss/models`. Install numpy, scipy, onnxruntime, sentencepiece, huggingface_hub, vosk, sherpa-onnx, and obtain the linked official Vosk-small-ru-0.22 and CAMPPlus speaker model releases. Run `python bench.py 2` (stop full mode on runaway outputs), `python refine.py`, then `python score.py`. Score script uses private paired comparison in `../nano-input/` for held-out references; filenames are placeholders for the original authorized local files. This branch contains scripts only, no private prompts or model weights. The earlier Piper/VITS trial remains at [research/chatterbox-lite](https://github.com/namelessamnesia/apphub/blob/research/chatterbox-lite/nocturne-lite-research/README.md).
