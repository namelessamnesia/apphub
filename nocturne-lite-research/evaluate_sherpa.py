import argparse, pathlib, time, numpy as np, json, sys, os
from scipy.io.wavfile import write
p=argparse.ArgumentParser();p.add_argument('--model',required=True);p.add_argument('--tokens',required=True);p.add_argument('--out',required=True,type=pathlib.Path);p.add_argument('--prompts',default='lite/teacher/prompts.tsv');p.add_argument('--threads',type=int,default=3);p.add_argument('--speed',type=float,default=1.0);p.add_argument('--noise-scale',type=float,default=.62);p.add_argument('--noise-scale-w',type=float,default=.68);a=p.parse_args()
import sherpa_onnx as so
a.out.mkdir(parents=True,exist_ok=True)
c=so.OfflineTtsConfig(model=so.OfflineTtsModelConfig(vits=so.OfflineTtsVitsModelConfig(model=a.model,tokens=a.tokens,data_dir='lite/py/piper_tts/espeak-ng-data',noise_scale=a.noise_scale,noise_scale_w=a.noise_scale_w),num_threads=a.threads))
t=time.monotonic();tts=so.OfflineTts(c);print('Load s',round(time.monotonic()-t,3),'sample rate',tts.sample_rate,flush=True)
for row in open(a.prompts):
 key,phrase=row.rstrip().split('\t',1)
 if not key.startswith('h'):continue
 t=time.monotonic();aud=tts.generate(phrase,sid=0,speed=a.speed);dt=time.monotonic()-t
 x=np.array(aud.samples,dtype='f');sr=aud.sample_rate
 if not np.isfinite(x).all() or len(x)<sr*.2:raise RuntimeError('Bad '+key)
 write(a.out/(key+'.wav'),sr,np.int16(np.clip(x,-1,1)*32767))
 print(key,round(len(x)/sr,3),round(dt,3),round(dt/(len(x)/sr),3),flush=True)
