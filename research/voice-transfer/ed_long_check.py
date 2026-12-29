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
from recog import rec
def piecewise(a,b,p):
    z=np.zeros_like(a)
    start=0
    seams=[]
    while start<len(a):
        end=min(start+96000,len(a))
        begin=max(0,start-4800)
        part=a[begin:min(len(a),end+4800)]
        y=model.run(None,dict(audio=np.pad(part,(0,960)),bank=b,params=p))[0]
        assert len(part)+480<=len(y)<=len(part)+960
        alpha=np.ones(end-start)
        if start:
            alpha[:960]=np.arange(960)/960
            seams.append(start)
        z[start:end]+=alpha*(y[start-begin:end-begin]-z[start:end])
        if end==len(a):
            break
        start=end-960
    return z,seams
for i,actor in enumerate(json.load(open('Nocturne-six.nvoice'))['defaults']):
    data=np.fromfile(f'slot{i}.bin','<f4')
    b=data[20480:].reshape(-1,1026);p=data[:20480].reshape(20,-1)
    x=np.load(f'signal{actor}8.npz')['x']
    a=rate(x,R,16000)
    t=time.time()
    z,seams=piecewise(a,b,p)
    elapsed=time.time()-t
    assert seams and np.isfinite(z).all() and abs(z).max()>.01
    y=rate(shape(a,z),16000,R)
    y=np.pad(y,(0,len(x)-len(y)))
    assert len(y)==len(x)
    steps=abs(np.diff(z))
    ratios=[max(steps[j-1],steps[j+959])/np.maximum(1e-6,np.percentile(steps[j-480:j+1440],99)) for j in seams]
    print(i,'rtf',round(elapsed*16000/len(a),3),'edges',np.round(ratios,3),'ASR',rec(y),flush=True)
