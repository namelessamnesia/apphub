"""Quality gated corpus preparation. Raw speaker data and transcripts remain local."""
import pathlib, json, re, sys, shutil, math, numpy as np
from scipy.io.wavfile import read, write
from scipy.signal import resample_poly
import vosk
sys.path.insert(0,'.')
from verify import enc
def unit(a):return a/(np.linalg.norm(a,axis=-1,keepdims=True)+1e-9)
centres=np.stack([unit(unit(np.load(f'blind{i}.npz')['v']).mean(0)) for i in range(6)])
vosk.SetLogLevel(-1); model=vosk.Model('vosk-model-small-ru-0.22')
def norm(t):return re.findall(r'[а-я]+',t.lower().replace('ё','е'))
def wave(file):
 sr,x=read(file)
 x=x.astype('f')/(32768 if x.dtype==np.int16 else 1)
 if x.ndim>1:x=x.mean(1)
 return sr,x
def metrics(file,prompt):
 sr,x=wave(file);g=math.gcd(sr,16000);a=resample_poly(x,16000//g,sr//g)
 r=vosk.KaldiRecognizer(model,16000);r.AcceptWaveform(np.int16(np.clip(a*26000/max(.001,max(abs(a))),-32768,32767)).tobytes())
 heard=json.loads(r.FinalResult())['text'];scores=centres@unit(enc(a))
 return dict(exact=norm(prompt)==norm(heard),heard=heard,score=float(scores[5]),nearest=int(scores.argmax()),seconds=len(x)/sr)
def prepare():
 root=pathlib.Path(sys.argv[1] if len(sys.argv)>1 else 'lite/dataset');root.mkdir(exist_ok=True);(root/'wav').mkdir(exist_ok=True)
 prompts=dict(row.rstrip().split('\t',1) for row in open('lite/teacher/prompts.tsv'))
 rows=[];source_count=0;source_sec=0.;teacher=[];rejected=[]
 for f in sorted(pathlib.Path('lite/source').glob('selected-private-*.json')):
  for e in json.loads(f.read_text()):
   name=e['name'];src=pathlib.Path('lite/source/wav')/name
   dst=root/'wav'/name
   if not dst.exists():shutil.copyfile(src,dst)
   rows.append((name,e['text']));source_count+=1;source_sec+=e['seconds']
 for f in sorted(list(pathlib.Path('lite/teacher/wav').glob('t*.wav'))+list(pathlib.Path('lite/teacher-2/wav').glob('t*.wav'))):
  prompt=prompts[f.stem];m=metrics(f,prompt)
  if not m['exact'] or m['nearest']!=5 or m['score']<.58:
   rejected.append((f.stem,m));continue
  sr,x=wave(f);g=math.gcd(sr,22050);y=resample_poly(x,22050//g,sr//g)
  write(root/'wav'/f.name,22050,np.int16(np.clip(y,-1,1)*32767))
  # Duplicate teacher weight only; no holdout example enters training.
  for i in range(int(sys.argv[2]) if len(sys.argv)>2 else 3):
   new=f'teacher{i}_{f.name}';dst=root/'wav'/new
   if not dst.exists():shutil.copyfile(root/'wav'/f.name,dst)
   rows.append((new,prompt))
  teacher.append((f.stem,m))
 (root/'metadata.csv').write_text(''.join(f'{n}|{t}\n' for n,t in rows))
 report={'source_count':source_count,'source_seconds':round(source_sec,1),'teacher_count':len(teacher),'teacher_seconds':round(sum(m['seconds'] for _,m in teacher),1),'weighted_rows':len(rows),'accepted':teacher,'rejected':rejected}
 (root/'private-gate.json').write_text(json.dumps(report,ensure_ascii=False,indent=2))
 print({k:v for k,v in report.items() if k not in ('accepted','rejected')})
 print('rejected teacher',[(i,m['exact'],round(m['score'],3),m['nearest']) for i,m in rejected])
if __name__=='__main__':prepare()
