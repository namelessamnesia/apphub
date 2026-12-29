import json,sys,time,pathlib
import numpy as np
from scipy.io import wavfile
from scipy import signal
from pathlib import Path
root=Path(__file__).resolve().parent
sys.path.insert(0,str(root/'moss'))
from onnx_tts_runtime import OnnxTtsRuntime
p=root/'out';p.mkdir(exist_ok=True)
threads=int(sys.argv[1]) if len(sys.argv)>1 else 2
start=time.perf_counter()
rt=OnnxTtsRuntime(thread_count=threads,model_dir=root/'moss'/'models',sample_mode='fixed',max_new_frames=250)
print('INIT',time.perf_counter()-start,flush=True)
phrases=[
 'Мой ёж спит.',
 'Да, я тут.',
 'Стоит ли там завтра утром снова ждать?',
 'Ты точно ничего не забыл? — спросил он и улыбнулся.',
 'Когда за окном стих дождь, он медленно подошёл к двери, прислушался и тихо произнёс: «Теперь можно идти».',
 'Она улыбнулась и сказала: «Я вернусь к вечеру».',
 'Она молча посмотрела на него и кивнула.',
 'Стоит ли нам сегодня снова об этом говорить?',
]
t=time.perf_counter()
codes=rt.encode_reference_audio(root/'ref-hd.wav')
print('ENCODE',time.perf_counter()-t,'frames',len(codes),flush=True)
# Cache identical conditioning codes for fair warm measurements, never publish them.
original=rt.resolve_prompt_audio_codes
rt.resolve_prompt_audio_codes=lambda **kw:codes
for mode in ['fixed','full']:
 for i,txt in enumerate(phrases):
  target=p/f'{mode}-{i}.wav'
  if target.exists():continue
  t=time.perf_counter()
  try:
   result=rt.synthesize(text=txt,prompt_audio_path=root/'ref-hd.wav',output_audio_path=target,sample_mode=mode,enable_wetext=False,enable_normalize_tts_text=False,streaming=False,max_new_frames=250,seed=2026+i)
   sec=time.perf_counter()-t; dur=len(result['waveform'])/result['sample_rate']
   row=dict(mode=mode,phrase=i,text=txt,seconds=round(sec,3),audio_seconds=round(dur,3),rtf=round(sec/max(dur,1e-6),3),frames=len(result['audio_token_ids']),chunk_count=len(result['chunk_results']))
   print(json.dumps(row,ensure_ascii=False),flush=True)
   with (p/'metrics.jsonl').open('a') as f:f.write(json.dumps(row,ensure_ascii=False)+'\n')
  except Exception as e:print('ERROR',i,repr(e),flush=True)
