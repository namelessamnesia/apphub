import json,sys,time,torch
from pathlib import Path
import numpy as np
import soundfile as sf
from xvibe_pocket_tts import RussianTTS
root=Path(__file__).resolve().parent
p=root/'out';p.mkdir(exist_ok=True)
torch.set_num_threads(int(sys.argv[1]) if len(sys.argv)>1 else 2)
torch.set_num_interop_threads(1)
start=time.perf_counter()
tts=RussianTTS(auto_accent=False)
print('INIT',time.perf_counter()-start,flush=True)
t=time.perf_counter()
state=tts._voice_state(root/'ref-hd.wav')
tts._voice_state=lambda voice:state
print('ENCODE',time.perf_counter()-t,flush=True)
phrases=[
 'Мой ёж спит.',
 'Да, я тут.',
 'Стоит ли там завтра утром снова ждать?',
 'Ты точно ничего не забыл? — спросил он и улыбнулся.',
 'Когда за окном стих дождь, он медленно подошёл к двери, прислушался и тихо произнёс: «Теперь можно идти».',
 'Она улыбнулась и сказала: «Я вернусь к вечеру».',
 'Она молча посмотрела на него и кивнула.',
 'Стоит ли нам сегодня снова об этом говорить?'
]
marked=[
 'Мой ёж спит.',
 'Да, я тут.',
 'Ст+оит ли там з+автра +утром сн+ова ждать?',
 'Ты т+очно ничег+о не заб+ыл? — спрос+ил он и улыбн+улся.',
 'Когд+а за окн+ом стих дождь, он м+едленно подошёл к дв+ери, присл+ушался и т+ихо произнёс: «Теп+ерь м+ожно идт+и».',
 'Он+а улыбн+улась и сказ+ала: «Я верн+усь к в+ечеру».',
 'Он+а м+олча посмотр+ела на нег+о и кивн+ула.',
 'Ст+оит ли нам сег+одня сн+ова об э+том говор+ить?'
]
for mode,inputs in [('xvplain',phrases),('xvstress',marked)]:
 for i,txt in enumerate(inputs):
  target=p/f'{mode}-{i}.wav'
  if target.exists():continue
  t=time.perf_counter()
  try:
   chunks=[];first=None
   for ch in tts.generate_stream(txt,voice=root/'ref-hd.wav',auto_accent=False,seed=2026+i):
    if first is None:first=time.perf_counter()-t
    chunks.append(ch.numpy())
   audio=np.concatenate(chunks);sec=time.perf_counter()-t;dur=len(audio)/tts.sample_rate
   sf.write(target,audio,tts.sample_rate)
   row=dict(mode=mode,phrase=i,text=phrases[i],seconds=round(sec,3),audio_seconds=round(dur,3),rtf=round(sec/max(dur,1e-6),3),first=round(first,3))
   print(json.dumps(row,ensure_ascii=False),flush=True)
   with (p/'metrics.jsonl').open('a') as f:f.write(json.dumps(row,ensure_ascii=False)+'\n')
  except Exception as e:print('ERROR',i,repr(e),flush=True)
