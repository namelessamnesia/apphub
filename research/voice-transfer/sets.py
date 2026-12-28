from segment import *
from ai_edge_litert.interpreter import Interpreter
m=Interpreter(model_path='yam.tflite',num_threads=2);m.allocate_tensors()
def score(y):
 m.set_tensor(m.get_input_details()[0]['index'],y);m.invoke();return m.get_tensor(m.get_output_details()[0]['index'])[0]
for i in range(6):
 path=f'ref{i}.mp3' if i<5 else 'source.mp3'
 with sf.SoundFile(path) as f:
  end=int(len(f)/f.samplerate)-7
  starts=np.linspace(12,end,30,dtype=int)
  if os.path.exists(f"times{i}.txt"):starts=np.loadtxt(f"times{i}.txt",dtype=int,ndmin=1)
  items=[]
  for sec in starts:
   x,_=read(f,int(sec));y=resample_poly(x,320,441)
   if len(y)<95600:continue
   p=np.array([score(y[t:t+15600]) for t in range(0,80001,8000)])
   if p[:,132].max()>.30 or p[:,0].mean()<.67: continue
   v=voice(y);rms=np.sqrt(np.mean(x[:132000].reshape(-1,440)**2,axis=1))
   sn=20*np.log10(np.percentile(rms,95)/(np.percentile(rms,8)+1e-7))
   if sn<18:continue
   items.append((sec,v,x,sn))
  if not items: print(i,'no clean');continue
  centre=np.median([z[1] for z in items],0)
  selected=[z for z in items if cos(z[1],centre)>.70]
  print(i,len(items),len(selected),flush=True)
  if len(selected)<3:continue
  np.savez(f'set{i}.npz',wav=[z[2] for z in selected],v=[z[1] for z in selected],sec=[z[0] for z in selected])

