# Private dataset preparation. Only aggregate statistics leave this process.
import sys,glob,subprocess,json,os,re,math,numpy as np
from pathlib import Path
from scipy.signal import resample_poly
from scipy.io.wavfile import write
import vosk,parselmouth as pm
sys.path.insert(0,'.')
from verify import enc
vosk.SetLogLevel(-1)
src=glob.glob('ref2/*.mp3')[0];targetslot=5
root=Path('lite/source')
start=int(sys.argv[1]) if len(sys.argv)>1 else 30;duration=int(sys.argv[2]) if len(sys.argv)>2 else 900
decoded=root/f'window-{start}.pcm'
if not decoded.exists():
 subprocess.run(['ffmpeg','-hide_banner','-loglevel','error','-ss',str(start),'-i',src,'-t',str(duration),'-ar','16000','-ac','1','-f','s16le',str(decoded)],check=True)
pcm=np.memmap(decoded,dtype='<i2',mode='r')
model=vosk.Model('vosk-model-small-ru-0.22');r=vosk.KaldiRecognizer(model,16000);r.SetWords(True)
def unit(x):return x/(np.linalg.norm(x,axis=-1,keepdims=True)+1e-9)
centres=np.stack([unit(unit(np.load(f'blind{i}.npz')['v']).mean(0)) for i in range(6)])
accepted=[];n=0;discard={'size':0,'asr':0,'voice':0,'pitch':0}
def consider_words(words):
 global n
 if len(words)<4:return
 # Keep complete short sentences, do not infer missing words at boundaries.
 a=max(0,int((words[0]['start']-.07)*16000));b=min(len(pcm),int((words[-1]['end']+.11)*16000))
 dur=(b-a)/16000
 if not (1.7<=dur<=8.0):discard['size']+=1;return
 conf=np.array([w['conf'] for w in words]);mean=float(conf.mean())
 if mean<.92 or np.sum(conf<.80)>1:discard['asr']+=1;return
 x=np.array(pcm[a:b],dtype='f')/32768
 if max(abs(x))<.015:return
 v=unit(enc(x));scores=centres@v;score=float(scores[targetslot]);margin=score-max(np.delete(scores,targetslot))
 if scores.argmax()!=targetslot or score<.73 or margin<.035:discard['voice']+=1;return
 f=pm.Sound(x,16000).to_pitch(.01,55,350).selected_array['frequency'];voiced=(f>0).mean()
 if voiced<.30 or voiced>.90:discard['pitch']+=1;return
 text=' '.join(w['word'] for w in words).strip()
 if not re.search('[а-яё]',text):return
 n+=1
 name=f's{start}_{n:04d}.wav';y=resample_poly(x,441,320)
 # small, fixed fade on external cuts only; avoid altering speech timing.
 fade=min(110,len(y)//2);y[:fade]*=np.linspace(0,1,fade);y[-fade:]*=np.linspace(1,0,fade)
 write(root/'wav'/name,22050,np.int16(np.clip(y*32767,-32768,32767)))
 accepted.append({'name':name,'text':text.capitalize()+'.','seconds':dur,'confidence':mean,'score':score,'margin':margin})
 if n%20==0:print('accepted',n,round(sum(x['seconds'] for x in accepted),1),'s',flush=True)
def consider(result):
 words=result.get('result',[])
 while words:
  if words[-1]['end']-words[0]['start']<=7.7:
   consider_words(words);return
  candidates=[j for j in range(4,len(words)) if 3.0<=words[j-1]['end']-words[0]['start']<=7.7]
  if not candidates:discard['size']+=1;return
  # Prefer real pause boundaries, then a 5 second acoustic window.
  split=max(candidates,key=lambda j: (words[j]['start']-words[j-1]['end'])-.025*abs(words[j-1]['end']-words[0]['start']-5.0))
  consider_words(words[:split]);words=words[split:]
for offset in range(0,len(pcm),3200):
 chunk=pcm[offset:offset+3200].tobytes()
 if r.AcceptWaveform(chunk): consider(json.loads(r.Result()))
 if offset and offset%(16000*120)==0:print('processed',offset//16000,'s',flush=True)
consider(json.loads(r.FinalResult()))
(root/f'selected-private-{start}.json').write_text(json.dumps(accepted,ensure_ascii=False),encoding='utf-8')
(root/f'metadata-private-{start}.csv').write_text('\n'.join(f"{e['name']}|{e['text']}" for e in accepted)+'\n',encoding='utf-8')
print('selection',len(accepted),'clips',round(sum(x['seconds'] for x in accepted),1),'s',discard,flush=True)
