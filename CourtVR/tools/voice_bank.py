"""Build local Xenia audio at export time. No speech service or network at runtime."""
import json, re, sys, wave
from pathlib import Path
import torch

torch.set_num_threads(2)
model = torch.package.PackageImporter(sys.argv[1]).load_pickle("tts_models", "model")
dest = Path("voice/home")
dest.mkdir(parents=True, exist_ok=True)
count = 0
for group, lines in re.findall(r'^"(\w+)":(\[.*\])', Path("BlancheDialogue.gd").read_text(), re.M):
    for i, text in enumerate(json.loads(lines)):
        target = dest / f"{group}{i}.wav"
        if not target.exists():
            with torch.inference_mode():
                voice = model.apply_tts(text=text.replace("…", "."), speaker="xenia", sample_rate=24000)
            assert voice.numel() > 5000 and voice.abs().max() > 0.01
            pcm = (voice * (26000 / voice.abs().max())).short().numpy().tobytes()
            with wave.open(str(target), "wb") as f:
                f.setparams((1, 2, 24000, 0, "NONE", "NONE"))
                f.writeframes(pcm)
        count += 1
print("BANK_OK", count, flush=True)
assert count == 600
