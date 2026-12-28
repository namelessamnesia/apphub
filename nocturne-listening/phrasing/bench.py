"""Supply piper or qwen and the corresponding local directory. No network."""
from pathlib import Path
import csv, resource, sys, time, wave
import numpy as np

cases = [
    "В конце долгого путешествия мы вернулись домой.",
    "Он поднял лист. В тишине послышался шорох. На стол лёг ключ.",
    "Ты слышишь шум моря?",
    "Ты слышишь шум моря.",
    "— Стоит ли у двери охранник? — спросила Вера. — Стоит ли открывать дверь?",
    "Когда в узком коридоре наконец погас последний фонарь, мы ещё долго прислушивались к шагам за стеной, пока сквозь равномерный стук дождя не различили едва слышный свист.",
    "В 2024 г. мы прошли 12 км. За рекой виднелся старинный замок, а на двери висел замок.",
    "Он сказал: «Good morning!» — и тихо закрыл дверь.",
    "За два часа до рассвета мы с братом успели пройти по узкой тропинке мимо старой мельницы и вернуться к деревянному мосту через реку.",
    "В две тысячи двадцать четвёртом году мы прошли двенадцать километров. За рекой виднелся старинный замок, а на двери висел замок."
]

def engine(name, root):
    if name == "piper":
        import sherpa_onnx as so
        cfg = so.OfflineTtsConfig()
        cfg.model.num_threads = 3
        cfg.model.vits.model = str(next(root.glob("*.onnx")))
        cfg.model.vits.tokens = str(root/"tokens.txt")
        cfg.model.vits.data_dir = str(root/"espeak-ng-data")
        cfg.model.vits.noise_scale = .62
        cfg.model.vits.noise_scale_w = .68
        model = so.OfflineTts(cfg)
        def render(text):
            a = model.generate(text, sid=0, speed=.95)
            return np.asarray(a.samples), a.sample_rate
    elif name in ("qwen","sampled","more","expanded"):
        import torch
        from qwen_tts import Qwen3TTSModel
        torch.set_num_threads(4)
        torch.manual_seed(321)
        model = Qwen3TTSModel.from_pretrained(str(root),device_map="cpu",dtype=torch.bfloat16,attn_implementation="sdpa")
        def render(text):
            out, rate = model.generate_custom_voice(text=text, language="Russian", speaker="Ryan",
                max_new_tokens=260, **({} if name!="qwen" else dict(do_sample=False, subtalker_dosample=False)))
            return out[0], rate
    else:
        raise ValueError(name)
    return render

if __name__ == "__main__":
    name, path = sys.argv[1:3]
    start = time.perf_counter()
    render = engine(name, Path(path))
    print("load seconds", time.perf_counter()-start,flush=True)
    dest = Path(name+"-samples")
    dest.mkdir(exist_ok=True)
    with open(dest/"timing.csv","w") as f:
        w = csv.writer(f,lineterminator="\n")
        w.writerow(["index","seconds","synthesis","rtf","peakRSSKiB"])
        order={"sampled":[5,2,3], "more":[0,1,4,6,7,8], "expanded":[6,9]}
        for i in order.get(name,[5,2,3,0,1,4,6,7,8]):
            if name=="expanded":
                import torch
                torch.manual_seed(321)
            t = time.perf_counter()
            x, hz = render(cases[i])
            elapsed = time.perf_counter()-t
            assert len(x) and np.isfinite(x).all() and np.abs(x).max()>.001
            with wave.open(str(dest/f"{name}-{i}.wav"),"wb") as wav:
                wav.setparams((1,2,hz,0,"NONE","NONE"))
                wav.writeframes((np.clip(x,-1,1)*32767).astype("<i2").tobytes())
            duration = len(x)/hz
            row=[i,round(duration,3),round(elapsed,3),round(elapsed/duration,3),resource.getrusage(resource.RUSAGE_SELF).ru_maxrss]
            print(row,flush=True)
            w.writerow(row)
            f.flush()
