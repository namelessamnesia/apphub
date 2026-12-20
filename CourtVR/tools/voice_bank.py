"""Build local Xenia audio at export time. No speech service or network at runtime."""
import json, re, sys, wave
from pathlib import Path
import torch

torch.set_num_threads(2)
model = torch.package.PackageImporter(sys.argv[1]).load_pickle("tts_models", "model")
dest = Path("voice/home")
dest.mkdir(parents=True, exist_ok=True)
count = 0
def lessons():
    source = Path("BlancheLesson.gd").read_text()
    words = {k: json.loads(v) for k,v in re.findall(r"^const (OPEN|MOVE|END) = (.*)",source,re.M)}
    special = json.loads(re.search(r"const SPECIAL = (\{.*?\n\})", source, re.S)[1])
    for row in Path("WorkoutCatalog.gd").read_text().splitlines():
        if '"demo"' not in row: continue
        item = json.loads(row.strip().rstrip(","))
        ex = item["demo"]
        steps = item["steps"]
        for i,step in enumerate(steps):
            pool = words["OPEN" if i==0 else "END" if i==len(steps)-1 else "MOVE"]
            line = special[str(ex)][i] if str(ex) in special else pool[(ex+i)%len(pool)] + step
            yield f"tech_{ex}_{i}", line

home = re.findall(r'^"(\w+)":(\[.*\])', Path("BlancheDialogue.gd").read_text(), re.M)
clips = [(f"{group}{i}", text) for group, lines in home for i,text in enumerate(json.loads(lines))]
assert len(clips) == 1087
guests = json.loads(Path("HomeVisitors.gd").read_text().split("const CHAT=")[1].split("const RETURN=")[0])
speakers = {}
for i, row in enumerate(guests):
    for j in (0,3,4):
        key = f"guestline_{i}_{j}"
        speakers[key] = ["baya","kseniya","xenia","baya","kseniya","baya"][min(i,5)]
        clips.append((key,row[j]))
alarms = json.loads(re.search(r"^const ALARM=(.*)", Path("HomeVisitors.gd").read_text(), re.M)[1])
for i,line in enumerate(alarms):
    key = f"alarmguest{i}"
    speakers[key] = "baya"
    clips.append((key,line))
clips.extend(lessons())
for key, text in clips:
    target = dest / f"{key}.wav"
    if not target.exists() or key.startswith("guestline_"):
        if key == "hem_flirt1":
            # A short closed-mouth hum with a soft pitch fall and fading trill.
            t = torch.arange(28800) / 24000
            hz = 197 + 25 * torch.sin(3.4*t) + 3 * torch.sin(31*t)
            phase = torch.cumsum(hz * (2 * torch.pi / 24000), 0)
            envelope = torch.sin(t * (torch.pi / 1.2)).clamp_min(0) ** 1.4
            voice = envelope * (1 + .14*torch.sin(142*t)) * (
                phase.sin() + .32*(2*phase).sin() + .11*(3*phase).sin())
        else:
            with torch.inference_mode():
                voice = model.apply_tts(text=text.replace("…", "."), speaker=speakers.get(key,"xenia"), sample_rate=24000)
        assert voice.numel() > 5000 and voice.abs().max() > 0.01
        # Give each visitor a stable timbre without altering Blanche's recordings.
        if key.startswith("guestline_"):
            visitor = min(5, int(key.split("_")[1]))
            tone = [.08, -.08, .02, -.22, .19, .27][visitor]
            voice = voice + tone * (voice - torch.cat([voice[:1],voice[:-1]]))
        gain = 10500 if key == "hem_flirt1" else 26000
        pcm = (voice * (gain / voice.abs().max())).short().numpy().tobytes()
        with wave.open(str(target), "wb") as f:
            f.setparams((1, 2, 24000, 0, "NONE", "NONE"))
            f.writeframes(pcm)
    count += 1
print("BANK_OK", count, flush=True)
assert count == len(clips) and count == 1413
