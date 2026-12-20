"""One-time voice asset preparation for the personal, noncommercial Quest build.
Silero TTS, Russian v5_4_ru, https://github.com/snakers4/silero-models
"""
from pathlib import Path
import torch, soundfile as sf, numpy as np, json
torch.set_num_threads(2)
torch.manual_seed(71)
folder = Path("clips")
folder.mkdir(exist_ok=True)
lines = {
    "hello": ["Привет! Рада тебя видеть.", "Ну, привет. Я уже соскучилась.", "А вот и ты! Начнём?"],
    "go": ["Давай вместе.", "Ну что, поехали!", "Я с тобой. Начинаем."],
    "set": ["Отлично! А теперь немного отдохни.", "Молодец! Ещё один подход позади.", "Вот это настрой! Мне нравится.", "Так держать! Переведи дух.", "Умница! Давай передохнём.", "Ну всё, заслужил поцелуй."],
    "next": ["Здорово! Идём дальше?", "Ещё одно упражнение позади. Молодец!", "Как мне нравится с тобой заниматься!", "Отлично! Я тобой горжусь.", "Ну как ты? Давай чуть-чуть отдохнём."],
    "done": ["Мы закончили! Ты сегодня молодец.", "Всё! А теперь обещанный поцелуй.", "Спасибо за тренировку. Буду скучать!", "Готово! Улыбнёшься мне на прощание?"],
    "idle": ["Ну что ты так смотришь? Я же смущаюсь.", "Лови поцелуй.", "Мне нравится, когда ты рядом.", "Улыбнись мне. Вот так!"]
}
model = torch.package.PackageImporter("/tmp/ru.pt").load_pickle("tts_models","model")
model.to(torch.device("cpu"))
manifest={}
with torch.inference_mode():
    for group, phrases in lines.items():
        for i, phrase in enumerate(phrases):
            key=group+str(i)
            raw=model.apply_tts(text=phrase,speaker='xenia',sample_rate=48000)
            y=raw.cpu().float().numpy()
            nz=np.flatnonzero(np.abs(y)>.006)
            y=y[max(0,nz[0]-3200):nz[-1]+6000]
            y=y*(.87/max(.01,float(np.max(np.abs(y)))))
            sf.write(folder/(key+'.ogg'),y,48000,subtype='VORBIS')
            manifest[key]=phrase
            print(key, len(y)/48000, flush=True)
(folder/'lines.json').write_text(json.dumps(manifest,ensure_ascii=False))
del model
# Match the recorded words to acoustic frames, without running an ASR model in VR.
try:
    import torchaudio as ta
    bundle=ta.pipelines.MMS_FA
    am=bundle.get_model()
    tokenizer=bundle.get_tokenizer()
    aligner=bundle.get_aligner()
    trans=dict(zip("абвгдеёжзийклмнопрстуфхцчшщъыьэюя",
                   "a b v g d e e zh z i i k l m n o p r s t u f kh ts ch sh shch - y - e iu ia".split()))
    marks={}
    with torch.inference_mode():
        for name,phrase in manifest.items():
            y,sr=sf.read(folder/(name+'.ogg'), dtype="float32")
            x=ta.functional.resample(torch.from_numpy(y),sr,16000)
            chars=[c for c in phrase.lower() if c in trans and trans[c]!='-']
            tokens=tokenizer([trans[c] for c in chars])
            prob,_=am(x.unsqueeze(0))
            times=aligner(prob[0],tokens)
            step=len(y)/sr/prob.size(1)
            marks[name]=[[c,round(span[0].start*step,3),round(span[-1].end*step,3)] for c,span in zip(chars,times)]
    (folder/'marks.json').write_text(json.dumps(marks,ensure_ascii=False))
except Exception as err:
    print('Alignment unavailable', repr(err))
