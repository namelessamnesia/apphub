import numpy as np,onnxruntime as ort,time
ort.disable_telemetry_events()
o=ort.SessionOptions()
o.intra_op_num_threads=3
o.enable_cpu_mem_arena=False
o.enable_mem_pattern=False
o.graph_optimization_level=ort.GraphOptimizationLevel.ORT_ENABLE_BASIC
model=ort.InferenceSession("ed.onnx",sess_options=o,providers=['CPUExecutionProvider'])

import json
def rate(x,fr,to):
    cutoff=.93*min(1.,to/fr)
    t=np.arange(len(x)*to//fr)*fr
    k=np.arange(32)
    u=k[None,:]-15-np.arange(256)[:,None]/256
    kernel=cutoff*np.sinc(cutoff*u)*(.5+.5*np.cos(np.pi*u/16))
    kernel=(kernel/kernel.sum(1)[:,None]).astype('f')
    return (x[(t[:,None]//to-15+k).clip(0,len(x)-1)]*kernel[t%to*256//to]).sum(1)
def shape(x,y):
    def env(x):
        s=(np.pad(x,(0,(-len(x))%160)).reshape(-1,160)**2).sum(1)
        z=np.sqrt(np.convolve(np.pad(s,4,mode='edge'),[.002,.018,.089,.232,.318,.232,.089,.018,.002],'valid')+1.e-8)
        return z/z.max()
    gain=np.clip(((env(x)+.001)/(env(y)+.001))**.58,.25,1.6)
    return (y*np.interp(np.arange(len(x)),np.arange(len(gain))*160+80,gain)).astype('f')

R=22050
lengths=[];elapsed=[]
for i,actor in enumerate(json.load(open('Nocturne-six.nvoice'))['defaults']):
 data=np.fromfile(f'slot{i}.bin','<f4')
 b=data[20480:].reshape(-1,1026);p=data[:20480].reshape(20,-1)
 for n in range(3,6):
  x=np.load(f'signal{actor}{n}.npz')['x']
  a=rate(x,R,16000)
  t=time.time()
  z=model.run(None,dict(audio=np.pad(a,(0,960)),bank=b,params=p))[0]
  elapsed.append(time.time()-t);lengths.append(len(a)/16000)
  assert len(a)+480<=len(z)<=len(a)+960 and np.isfinite(z).all() and abs(z).max()>.01
  y=rate(shape(a,z[:len(a)]),16000,R)
  y=np.pad(y,(0,len(x)-len(y)))
  print(i,n,round(elapsed[-1],3),round(lengths[-1],3),round(np.max(abs(y)),2),flush=True)
print('rtf',sum(elapsed)/sum(lengths))
