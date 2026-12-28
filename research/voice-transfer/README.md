# Six voices, matched source experiment

Desktop only. No changes to builds 173 or 174. Run in a private directory outside Git. Keep recordings, model weights, caches, embeddings and outputs local.

Use Python, CPU torch 2.6, numpy, scipy, soundfile, praat-parselmouth, onnxruntime, sherpa-onnx, ai-edge-litert and vosk. Supply the app assets/silero directory, your own Nocturne-six.nvoice with six vectors, bases and defaults, private ref0.mp3 through ref4.mp3 and source.mp3 (slot 5). Optional times0.txt through times5.txt contain screened nonoverlapping start seconds, one per line. Check speaker and noise manually. Require at least three accepted windows per speaker. Private selections are omitted so new runs will vary.

Place YAMNet in yam.tflite, 3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx in speaker.onnx and vosk-model-small-ru-0.22 in the working directory. Place [kNN-VC](https://github.com/bshall/knn-vc) in knn/knn-vc-master and its [weights](https://github.com/bshall/knn-vc/releases/tag/v0.1) WavLM-Large.pt and prematch_g_02500000.pt in knn/. Only use trusted checkpoints. Run sequentially in an isolated offline environment.

```sh
set -e
for script in sets signal6 guard2 compare_knn hybrid bench hcheck clips
do
  python3 "$script.py"
done
```

Each of three manually accented prompts uses one saved Silero waveform per stock actor for all methods. Long prompt uses ка́тер. A approximates full OpenVoice with consonant recovery. Guard pins unvoiced regions, consonants, 12 ms margins and the last word using duration estimates. Local displacement is bounded to 1.5 ms and rate variation to 7%. B uses layer 6 WavLM, four neighbours and prematched HiFi-GAN. C reranks 18 candidates by voicing and relative pitch, retaining 16% source features on voiced frames and 40% elsewhere. Audio exports match RMS within each comparison. No device playback or human listening assessment.

|Method|Median relative F0 error in semitones|Voicing mismatch|Vosk word edits / 138|CAM++ top match|
|---|---:|---:|---:|---:|
|Silero|0|0%|12|n/a|
|A|0.438|5.52%|15|4/6|
|Guard|0.430|5.52%|17|4/6|
|B|1.277|8.19%|23|6/6|
|C|0.772|5.70%|24|partial, excluded|

Praat 5 ms steps, common time span, median absolute pitch residual after subtracting each utterance's median register shift on jointly voiced frames. B lost up to 20 ms of duration. Guard preserved estimated final words sample for sample in all 18 comparisons. Final words лист, камыш, воде were recognized in every condition. This does not establish consonant fidelity. Vosk often merges ключ и into ключи even on Silero. Results vary by decoding order. C recognition was measured separately without speaker extraction after a telemetry request was blocked. CAM++ compares concatenated prompts with the last two selected six-second windows per speaker, excluded from retrieval. Same recording conditions, possible prior profile overlap and only three prompts limit generalization. B increased target cosine for every slot. Neither recognition nor speaker ranking measures listener preference.

Keep defaults. B trades pitch and intelligibility for a better speaker score. C partially restores pitch tracking with no demonstrated word gain. Next test independent recordings, blinded speaker preference, phrase timing and final consonants before integration. MIT code alone does not clear weight redistribution. Full downloads total 1.33 GB, estimated 421 MB for six-layer parameters plus vocoder before banks and runtime. Desktop offline inference works. ARM memory, thermals and sustained throughput remain untested. Existing compact profiles alone cannot supply a retrieval bank.
