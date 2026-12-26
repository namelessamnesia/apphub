"""Silero v5_6_ru. Export the publisher's CPU graphs to Android Lite, without network inference."""
import sys, json, wave, os
from pathlib import Path
import torch
from torch.jit.mobile import _load_for_lite_interpreter
torch.set_num_threads(2)
dst = Path(sys.argv[2])
imp = torch.package.PackageImporter(sys.argv[1])
bundle = imp.load_pickle("tts_models", "model")
speech = bundle.packages[0]
model = speech.models[0].eval()
print("TTS input schema",model.forward.schema)
print("TTS symbols",sorted(speech.symbol_to_id))
info = imp.import_module("tts_package.multi_acc_v3_package")
data = dict(chars=speech.symbol_to_id, speakers=speech.speaker_to_ids[0], types=getattr(info,'TYPE2ID',{}))
accent = speech.accentor.accentor
def marked(word, loc):
    at, yo = loc
    if 0 <= yo < len(word) and word[yo]=="е":
        return word[:yo]+"ё"+word[yo+1:]
    if 0 <= at < len(word) and word[at] in "аиоуэыюяеё":
        return word[:at]+"+"+word[at:]
    return word

data["stress"]={word:marked(word,loc) for word,loc in accent.exceptions.items()}
assert set(data["speakers"]) >= {"baya","aidar","kseniya","eugene","xenia"}
assert set(data["types"]) >= {"st","wh_q","general_q","alternative_q","tag_q","exclam"}
print("Silero",data["speakers"],"dictionary",len(data["stress"]))
(dst / "ru.json").write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")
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
        if dst.name == 'samples' or os.getenv('NOCTURNE_QA_FAMILY')=='1':
            with wave.open(str(dst/(speaker+'.wav')),'wb') as out:
                out.setparams((1,2,24000,0,"NONE","NONE"))
                out.writeframes(pcm.tobytes())
