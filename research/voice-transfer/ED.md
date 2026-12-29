# Nocturne Books 175 · optional E+D

[Android build and unit tests](https://github.com/namelessamnesia/apphub/actions/runs/52414064297) · [APK archive](https://github.com/namelessamnesia/apphub/actions/runs/52414064297/artifacts/18099607305) · [Android instrumented run](https://github.com/namelessamnesia/apphub/actions/runs/52415773064)

APK 547,013,284 bytes. Version code 175, package app.nocturne.debug. SHA-256 ed69f86baf4194abc3d3864145e6918d246edc7bfbf4e5d1270539284fefdcd7. Android signature certificate e89ad8dd23bae85b827d9c56048c7cdc0fa7edcec45dcf5546cb02614f42cb25 matches build 174. CI counted 57 nonempty background assets and 3 bundled profiles. No stable release replaced.

## Use

Install over the matching signed build. On 64-bit Android open the family voice settings and tap «Добавить E+D из файла .ned». Select the separately supplied private package, 489,314,088 bytes. It contains the shared conversion graph, six private profiles and six retrieval banks. Keep the package private. Allow space for both download and installed copy. The importer checks the complete pinned digest before activation. The pack extends a matching profile list, keeps local delivery settings, and rejects incompatible lists. Preserve backups of custom settings before import. «Вернуть прежнее звучание» switches back without deleting the banks. The full reset removes local changes.

Russian family IDs 15–20 use E+D when selected and matching. Other voices and English keep their earlier paths. Prior soft conversion applies only to the old path. The model is a separate opt-in download, works offline after installation, and does not require a server account. No third-party weights, reference recordings, private embeddings or synthesized examples are committed. Do not redistribute the package.

## Method

The base is [E](HELDOUT.md), using blockwise linear transport fitted on three calibration sentences, then retrieval in partially mapped feature space. The adjacent-frame score, relative pitch penalty, voiced/unvoiced agreement and increased source contribution at fast transitions borrow from D. Pitch in the mobile graph uses 40 ms autocorrelation windows. One HiFi-GAN pass synthesizes output. A silent guard covers the decoder hop, and duration is restored on the input clock. The player uses 6 s blocks with context and a 60 ms crossfade. No threshold-based deletion of endings from the exploratory [tail probe](TAIL.md).

## Reproduction

Run in a separate private scratch directory. Start from the [lab prerequisites](README.md) and filtered per-speaker set0.npz through set5.npz. Keep reference windows separated from holdout anchors. Include onnx 1.17, kaldi-native-fbank, onnxruntime 1.22.1 and torch 2.6 CPU. Copy metrics.py, guard2.py, recog.py, offline_cam.py and ed_*.py from this directory, **then** use adaptive.py, ed.py and bundle.py from ../../nocturne-books/edlab. These are the export dependencies without a batch job at import. Model checksums are in fixture.sh. Use only trusted local weights.

```sh
python ed_calibration.py
python ed_banks.py
python ed.py
python ed_compare.py
python ed_compare.py --fresh
python ed_ort.py
```

The Android app accepts only its pinned package. A self-generated package will have a different digest. The CI-only fixture uses stock speech and a separate digest in its emulator working copy. It never enters the APK artifact.

## Measurements

Different reference selections, new resampling and guard padding mean only paired rows in this experiment are directly comparable. Both candidates receive the same Silero input. Source stress is manual for this test. Use the normal app path to assess text normalization. Latency excludes loading and Silero. E+D ONNX ran 18/18 probes on desktop CPU, total inference time / audio duration 0.506. Six short questions had waveform correlation above 0.99999 between the exported graph and the PyTorch candidate. This checks numerical equivalence only.

|Set and method|F0 residual, semitones|Voicing mismatch|Tail band deviation, dB|Vosk word edits|Last word errors|Mean CAM++ cosine|
|---|---:|---:|---:|---:|---:|---:|
|3 prompts · E|0.789|10.91%|2.758|13/150|0/18|0.660|
|3 prompts · E+D|0.703|7.88%|3.209|18/150|0/18|0.614|
|2 new prompts · E|0.799|7.59%|3.547|4/114|0/12|0.645|
|2 new prompts · E+D|0.790|7.16%|2.780|7/114|0/12|0.621|

The second pair of prompts was rerun with the manual stress corrected to «до́мом». Discard earlier output with the incorrect manual accent. Repeated ASR passes may differ slightly. The synthetic source and retrieval candidates share prompts, so a word edit is not evidence of a specific production mistake. One recurring Russian segmentation ambiguity is «блокнот и» versus «блокноты». All 30 final words survived recognition per method. This does not establish preservation of weak final consonants. The tail metric moved in opposite directions on the two sets. Short desktop measurements also showed that a -34 dB activity threshold can move by ~100 ms at the end even with a fixed sample count.

Both candidates ranked their corresponding held-out target first for each of six voices on both sets. E+D lowered absolute target cosine for all six. Relative pitch tracking and the binary voicing metric improved in aggregate, with smaller gains on the new set. Additional context and source retention trade some timbre similarity and word recognition for those gains. D's pitch estimator has also changed for portability. These comparisons cannot isolate the effect of a single component. Keep the mode optional and do not describe it as a perceptually verified upgrade. No independent human listening or physical ARM battery/throughput test here. Prioritize an adjustable source contribution, validation against other recording sessions, and a separate comparison of phoneme boundaries before considering any default change.

## Android and continuity

The first test invocation stopped at the normal speech-permission precondition. The only change for [the rerun](https://github.com/namelessamnesia/apphub/commit/44101d0b59b9a4b9b2833c47a75107a5cd12cbb8) was calling the same isolated emulator fixture setup used by existing tests. Application code is unchanged from the APK. On API 34 x86_64 the four tests passed. All six synthetic slots went through Speech.render and incremented the E+D counter. Switching off and on, malformed file rejection, and the normal player regression suite passed. Separate tests exercised two FB2 chapter transitions, cast change and seek through slot 20, fixture and live import autoplay. Those long player and network tests used existing defaults, not E+D.

The neutral fixture changes the test-only digest and uses a synthetic reference bank and identity transport, not the private pack. After the first slot, successive 55–60 kB short WAVs were logged roughly 5.3 seconds apart. The emulator is slower than real-time for this workload. This does not predict ARM performance. Expect possible stalls. Use the previous mode on slow or memory-constrained devices. No physical phone test, no private-profile playback on the emulator and no guarantee of gapless E+D.

Run ed_long_input.py and ed_long_check.py for a separate 6.81–9.66 second neutral prompt exceeding the 6 s inference block. All six desktop graph runs preserved sample count and passed the shape checks. The larger edge step divided by local 99th-percentile step was 0.039–0.881 across the six joins. Vosk returned the final word «парк» for all six. It confused «он остановился» on both source actors as well as conversions. No listening judgement follows from those checks.
