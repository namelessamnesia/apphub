"""Reproducible listening test with only the stock English TTS, on original prose."""
from pathlib import Path
import sys, wave
import numpy as np
import sherpa_onnx as so

root = Path(sys.argv[1])
settings = {key: str(root / (key + ".int8.onnx")) for key in (
    "duration_predictor", "text_encoder", "vector_estimator", "vocoder")}
settings.update(tts_json=str(root / "tts.json"), unicode_indexer=str(root / "unicode_indexer.bin"),
                voice_style=str(root / "voice.bin"))
cfg = so.OfflineTtsConfig(model=so.OfflineTtsModelConfig(
    supertonic=so.OfflineTtsSupertonicModelConfig(**settings), num_threads=3))
assert cfg.validate()
engine = so.OfflineTts(cfg)
out = Path("samples")
out.mkdir(exist_ok=True)
tests = ["It was a quiet evening. Could you hear the waves?",
         "I'd almost forgotten the sound of their voices. Did you remember to lock the door?"]
for sid in [5, 6, 7, 8, 9, 2]:
    for n, phrase in enumerate(tests):
        for mode in ["baseline", "sentence"]:
            cfg = so.GenerationConfig()
            cfg.sid, cfg.extra = sid, {"lang": "en"}
            cfg.speed, cfg.num_steps = (.95, 6) if mode=="baseline" else (.93, 8)
            samples=[]
            for index, part in enumerate([phrase] if mode=="baseline" else phrase.replace(". ", ".\n").splitlines()):
                y=engine.generate(part, cfg)
                x=np.asarray(y.samples)
                assert np.isfinite(x).all() and np.abs(x).max()>.01
                if index: samples.append(np.zeros(y.sample_rate//6))
                samples.append(x)
            arr=np.concatenate(samples)
            print(sid, n, mode, round(len(arr)/y.sample_rate,2))
            with wave.open(str(out / f"en-{sid}-{n}-{mode}.wav"),"wb") as dst:
                dst.setparams((1,2,y.sample_rate,0,"NONE","NONE"))
                dst.writeframes((arr.clip(-1,1)*32767).astype("<i2").tobytes())
