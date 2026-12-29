import json,time,sys
from pathlib import Path
root=Path(__file__).resolve().parent
sys.path.insert(0,str(root/'moss'))
from onnx_tts_runtime import OnnxTtsRuntime
p=root/'out'
rt=OnnxTtsRuntime(thread_count=4,model_dir=root/'moss'/'models',sample_mode='fixed',max_new_frames=200)
phrases={0:'Мой ёж спит.',2:'Стоит ли там завтра утром снова ждать?',6:'Она молча посмотрела на него и кивнула.',7:'Стоит ли нам сегодня снова об этом говорить?'}
for name,ref,seed in [('single',root/'ref-a.wav',2026),('old',root/'ref-old-long.wav',2041)]:
 t=time.perf_counter();codes=rt.encode_reference_audio(ref);print('ENCODE',name,len(codes),time.perf_counter()-t,flush=True)
 rt.resolve_prompt_audio_codes=lambda **kw:codes
 for i,txt in phrases.items():
  target=p/f'{name}-{i}.wav'
  if target.exists():continue
  try:
   t=time.perf_counter();z=rt.synthesize(text=txt,prompt_audio_path=ref,output_audio_path=target,sample_mode='fixed',enable_wetext=False,enable_normalize_tts_text=True,streaming=False,max_new_frames=200,seed=seed+i)
   sec=time.perf_counter()-t;dur=len(z['waveform'])/z['sample_rate']
   row=dict(mode=name,phrase=i,text=txt,seconds=round(sec,3),audio_seconds=round(dur,3),rtf=round(sec/max(dur,1e-6),3),frames=len(z['audio_token_ids']),chunk_count=len(z['chunk_results']),threads=4)
   print(json.dumps(row,ensure_ascii=False),flush=True)
   with (p/'metrics.jsonl').open('a') as f:f.write(json.dumps(row,ensure_ascii=False)+'\n')
  except Exception as e:print('ERROR',i,repr(e),flush=True)
