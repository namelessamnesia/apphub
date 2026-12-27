"""Short, authored probes only. Inspect predicted durations and listen before/after conversion."""
from pathlib import Path
import json
import re

import numpy as np
import onnxruntime as ort
from scipy.io.wavfile import write
from scipy.signal import resample_poly
import torch
from torch.jit.mobile import _load_for_lite_interpreter

torch.set_num_threads(2)
ru = Path("assets/silero")
dest = Path("samples")
dest.mkdir(exist_ok=True)
meta = json.loads((ru/"ru.json").read_text())
# Only the factory anchors of the 15 synthetic voices. No personal speaker data.
stock = json.loads((ru.parent/"speech/diction.txt").read_text())
assert len(stock)==15
tts = _load_for_lite_interpreter(str(ru/"ru.ptl"))
options = ort.SessionOptions()
options.intra_op_num_threads = 2
net = ort.InferenceSession(str(ru/"colour.onnx"), options, providers=["CPUExecutionProvider"])


def save(name, y):
    y = y / max(np.max(np.abs(y)), .01)
    write(dest/(name+".wav"), 22050, (y*29000).astype("<i2"))


def convert(y, actor, profile, scale):
    # Model comparison only. Release verification uses the Kotlin signal path.
    x = np.pad(y, (5120, 5120+(-len(y))%256))
    spec = torch.stft(torch.from_numpy(np.pad(x, 384, mode="reflect")), 1024, 256,
                      window=torch.hann_window(1024), center=False, return_complex=True)
    mag = (spec.abs().square()+1e-6).sqrt().numpy()[None]
    noise = np.random.default_rng(321).normal(size=(1, 192, mag.shape[-1]))
    arr = lambda v: np.array(v, dtype=np.float32).reshape(1, 256, 1)
    wav = net.run(None, dict(spec=mag, source=arr(stock[[11,13][actor]]),
                             target=arr(stock[profile]), noise=(noise*scale).astype("f")))[0]
    return wav.ravel()[5120:5120+len(y)]


@torch.inference_mode()
def probe(tag, line, kind, focus, actor, profile, mode):
    sentence = "|"+line+"~"
    seq = torch.tensor([[meta["chars"][ch] for ch in sentence]])
    sid = torch.tensor([meta["speakers"][["aidar", "eugene"][actor]]])
    typ = torch.zeros_like(seq)
    typ[:, 1:-1] = meta["types"][kind]
    r = torch.ones_like(seq, dtype=torch.float)
    pitch = torch.ones_like(r)
    r[:, 1:-2] = .81 if actor else .95
    mask = None
    if focus:
        a = sentence.index(focus)
        mask = torch.zeros_like(seq)
        mask[:, a:a+len(focus)] = 3
    vowels = "аоуэиыеёяю"
    for m in re.finditer("[а-яё+]+", sentence):
        word = m[0].replace("+", "")
        if sum(ch in vowels for ch in word)<2:
            continue
        last = max(i for i in range(*m.span()) if sentence[i] in vowels)
        if mode == "detail" and word.endswith(("ия","ие","ию","ого","его","лись","лся","лась","ний","ями")):
            r[:, last-1:m.end()] = .72 if actor else .78
        elif sentence[m.end()] in ".?!," or word.endswith(("ого","его","лись")):
            r[:, last-1:m.end()] *= (.88 if sentence[m.end()] in ".?!," else .92)
    for i in range(len(line)):
        p = i / (len(line)-1)
        pitch[0,i+1] = 1+.04*(.4-p+(1.85 if kind=="general_q" else -.38)*max(0,(p-.62)/.38))
    if mode == "focus":
        a = sentence.index(focus)
        for i in range(1,len(sentence)-1):
            pitch[0,i] = 1 + .115*np.exp(-.5*((i-(a+focus.index("+")+1.5))/2)**2) - (.04 if i>=a+len(focus)+1 else 0)
    result, durs = tts(seq, sid, 24000, None, r, pitch, None, None, "cpu", -1, False, typ, mask, None)
    name = f"stock-{tag}-{actor}-{mode}"
    print(name, "".join(f"{ch}{int(d)} " for ch,d in zip(sentence,durs.flatten().tolist())))
    y = resample_poly(result.flatten().numpy(), 147, 160)
    save(name+"-base", y)
    for k in profile:
        save(name+f"-{k}", convert(y, actor, k, 1))
        if mode in ("detail","focus"):
            save(name+f"-{k}-soft", convert(y, actor, k, .4))


for voice, profiles in ((0, [7]), (1, [8])):
    for variant in ["normal","detail"]:
        probe("ending", "в конц+е д+олгого путеш+ествия мы верн+улись дом+ой.", "st", "", voice, profiles, variant)
        probe("quiet", "в д+оме посл+ышались т+ихие шаг+и.", "st", "", voice, profiles, variant)
    for variant in ["normal","focus"]:
        probe("question", "ты сл+ышишь шум м+оря?", "general_q", "сл+ышишь", voice, profiles, variant)
        probe("different", "ты сл+ышишь шум м+оря?", "general_q", "м+оря", voice, profiles, variant)
