"""Verify the actual Russian speech pack on an original, identical passage for each preset."""
from pathlib import Path
import wave
import numpy as np
import sherpa_onnx as so

root = Path("nocturne/app/src/main/assets/speech")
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
phrase = "За окном тихо шёл дождь. Я открыл книгу и вдруг услышал знакомый голос. Неужели это ты?"
durations = []
for sid in range(10):
    g = so.GenerationConfig()
    g.sid, g.num_steps, g.extra = sid, 5, {"lang": "ru"}
    y = engine.generate(phrase, g)
    arr = np.asarray(y.samples)
    seconds = len(arr) / y.sample_rate
    rms = float(np.sqrt(np.mean(arr**2)))
    print(f"Voice {sid}, {seconds:.2f} s, RMS {rms:.4f}, {y.sample_rate} Hz")
    assert 2 < seconds < 18 and .005 < rms < .8 and np.isfinite(arr).all()
    durations.append(len(arr))
    with wave.open(str(out / f"ru-{sid}.wav"), "wb") as f:
        f.setparams((1, 2, y.sample_rate, 0, "NONE", ""))
        f.writeframes((arr.clip(-1,1)*32767).astype("<i2").tobytes())
assert len(set(durations)) >= 3
