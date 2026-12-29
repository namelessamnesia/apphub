import json,sys,re,subprocess,statistics
from pathlib import Path
import numpy as np
import sherpa_onnx
from vosk import Model,KaldiRecognizer,SetLogLevel
root=Path(__file__).resolve().parent
SetLogLevel(-1)
m=Model(str(root/'vosk-model-small-ru-0.22'))
extractor=sherpa_onnx.SpeakerEmbeddingExtractor(sherpa_onnx.SpeakerEmbeddingExtractorConfig(model=str(root/'speaker.onnx'),num_threads=1,provider='cpu'))
def pcm(path,start=None,end=None):
 args=['ffmpeg','-v','error','-i',str(path)]
 if start is not None: args+=['-ss',str(start),'-t',str(end-start)]
 args+=['-ac','1','-ar','16000','-f','s16le','-']
 return np.frombuffer(subprocess.check_output(args),dtype='<i2').astype('float32')/32768
def emb(x):
 s=extractor.create_stream();s.accept_waveform(16000,x);s.input_finished()
 v=np.asarray(extractor.compute(s));return v/np.linalg.norm(v)
def recognize(x):
 r=KaldiRecognizer(m,16000)
 y=(x*32768).astype('<i2').tobytes(); segments=[]
 for i in range(0,len(y),8000):
  if r.AcceptWaveform(y[i:i+8000]):segments.append(json.loads(r.Result()).get('text',''))
 segments.append(json.loads(r.FinalResult()).get('text',''))
 return ' '.join(z for z in segments if z)
def norm(s):return re.findall('[а-яёa-z0-9]+',s.lower().replace('ё','е'))
def wer(ref,hyp):
 a,b=norm(ref),norm(hyp); d=list(range(len(b)+1))
 for i,x in enumerate(a,1):
  nd=[i]
  for j,y in enumerate(b,1):nd.append(min(nd[-1]+1,d[j]+1,d[j-1]+(x!=y)))
  d=nd
 return d[-1],len(a)
def analyze(x):
 e=np.sqrt(np.mean(x[:len(x)//320*320].reshape(-1,320)**2,axis=1)+1e-12)
 good=np.where(e>max(.002, e.max()/100))[0]
 return dict(rms=round(float(np.sqrt(np.mean(x*x))),4),tail=round((len(e)-1-good[-1])*.02,2) if len(good) else None)
p=root.parent/'nano-input'/'Nosferatu-HD-vs-Lite.wav'
ref=emb(pcm(root/'ref-hd.wav'))
for i,(a,b) in enumerate([(0,2.28),(3.2,5.9),(21.15,23.5),(24.48,27.1)]):
 x=pcm(p,a,b)
 print('old',i,round(float(ref@emb(x)),3),recognize(x),flush=True)
for f in sorted((root/'out').glob('*.wav')):
 try:
  x=pcm(f); h=recognize(x); sim=float(ref@emb(x))
  print(f.name,round(sim,3),h,analyze(x),flush=True)
 except Exception as e:print(f.name,'ERROR',str(e),flush=True)
