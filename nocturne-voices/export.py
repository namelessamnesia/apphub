"""Silero v5_6_ru. Export the publisher's CPU graphs to Android Lite, without network inference."""
import sys, json, wave
from pathlib import Path
import torch
from torch.jit.mobile import _load_for_lite_interpreter
torch.set_num_threads(2)
dst = Path(sys.argv[2])
imp = torch.package.PackageImporter(sys.argv[1])
bundle = imp.load_pickle("tts_models", "model")
speech = bundle.packages[0]
model = speech.models[0].eval()
info = imp.import_module("tts_package.multi_acc_v3_package")
data = dict(chars=speech.symbol_to_id, speakers=speech.speaker_to_ids[0], types=getattr(info,'TYPE2ID',{}))
print('RESULT', data, model.forward.schema)
print('RESULT',speech.preprocess_tacotron('д+ом?'))
(dst / "ru.json").write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")
accent = speech.accentor.accentor
print('RESULT',accent.model.forward.schema, list(accent.exceptions.items())[:4])
test = accent.model(["проверка","училась","молоко","где","навсегда"])
print("RESULT accents", str(test)[:850])
print("RESULT example",speech.preprocess_tacotron("на н+абережной, зажгл+ись!"))
accent.model._save_for_lite_interpreter(str(dst/"accent.ptl"))
with torch.inference_mode():
    torch.jit.freeze(model)._save_for_lite_interpreter(str(dst/"ru.ptl"))
    lite = _load_for_lite_interpreter(str(dst/"ru.ptl"))
    phrase = "на н+абережной зажгл+ись фонар+и. ты сл+ышишь, как шум+ит м+оре?"
    seq = speech.preprocess_tacotron(phrase)[0].unsqueeze(0)
    for speaker in ["baya", "aidar", "kseniya", "eugene", "xenia"]:
        who = torch.tensor([data['speakers'][speaker]])
        ones = torch.ones_like(seq,dtype=torch.float)
        args = [seq, who, 24000, None, ones, ones, None, None, "cpu", -1, False, torch.zeros_like(seq), None]
        a = lite(*args)
        pcm = (a[0].reshape(-1).clamp(-1,1)*32767).short().numpy()
        print("RESULT",speaker,len(pcm),pcm.max())
        assert len(pcm)>24000 and pcm.max()>500
        if dst.name == 'samples':
            with wave.open(str(dst/(speaker+'.wav')),'wb') as out:
                out.setparams((1,2,24000,0,"NONE","NONE"))
                out.writeframes(pcm.tobytes())
