import numpy as np,soundfile as sf,re,json,vosk
from scipy.signal import resample_poly
vosk.SetLogLevel(-1)
m=vosk.Model('listen/vosk-model-small-ru-0.22')
def asr(x):
 a=vosk.KaldiRecognizer(m,16000)
 a.AcceptWaveform((resample_poly(x,320,441)*25000).clip(-32767,32767).astype('<i2').tobytes())
 return json.loads(a.FinalResult())['text'].replace('ё','е').split()
def dist(a,b):
 t=list(range(len(b)+1))
 for i,w in enumerate(a):
  row=[i+1]
  for j,v in enumerate(b):row.append(min(t[j]+(v!=w),t[j+1]+1,row[-1]+1))
  t=row
 return t[-1]
for slot,path in enumerate(['private/0-','private/1-','private/2-','comparator/']):
 scores=[]
 for i in range(5):
  s=str(np.load(f'private/measure1D{i}.npz')['s']).replace('+','').replace('ё','е')
  words=re.findall('[а-я]+',s)
  ys=[sf.read(path+('D' if slot<3 else '')+str(i)+'.wav')[0]]
  if slot<3:ys.append(np.load(f'private/test{slot}_{i}.npz')['y'])
  guesses=[asr(y) for y in ys]
  scores.append([len(words)]+[dist(words,g) for g in guesses])
  print(slot,i,scores[-1],[' '.join(g[-3:]) for g in guesses],flush=True)
 print('total',np.sum(scores,0),flush=True)
