from metrics import *
import torch
torch.set_num_threads(2)
m=torch.jit.load('assets/silero/ru.ptl',map_location='cpu').eval()
chars=json.load(open('assets/silero/ru.json'))['chars']
vc=net('colour')
def convert(x):
 S=spec(np.pad(x,(5120,5120+(-len(x))%256)))
 y=vc.run(None,dict(spec=S,source=np.array(pack['bases'][actor],'f').reshape(1,256,1),target=np.array(pack['vectors'][slot],'f').reshape(1,256,1),noise=np.random.default_rng(321).standard_normal((1,192,S.shape[2])).astype('f')))[0].ravel()[5120:5120+len(x)]
 def energy(a):return (a[:len(a)//220*220].reshape(-1,220)**2).sum(1)
 a,b=energy(x),energy(y)
 v=np.clip((.25*energy(np.diff(x,prepend=x[0]))/(a+1e-9)-.088)/.19,0,1)*np.clip(.9*np.sqrt(a*b.mean()/a.mean()/(b+1e-10))-1,0,.72)
 v[(a<a.mean()*.0025)|(b<b.mean()*.0008)]=0
 y*=1+np.interp(np.arange(len(y)),np.arange(len(v))*220+110,np.convolve(v,[.2,.6,.2],'same'),left=0,right=0)
 return y
phrases=['за окн+ом м+едленно г+аснет св+ет.','ты сл+ышишь ш+орох у двер+и?','он п+однял л+ист, закр+ыл блокн+от и в+ыключил св+ет.','из +окон стар+инного з+амка б+ыло в+идно, как ст+орож запир+ает дверн+ой зам+ок.','когд+а посл+едний п+оезд скр+ылся за повор+отом, я ост+ался на пуст+ой платф+орме и вдр+уг зам+етил, что в окн+е деж+урного вс+ё ещ+ё гор+ит св+ет.']
@torch.inference_mode()
def run(s,r,p,e):
 ids=torch.tensor([[chars[c] for c in '|'+s+'~']])
 rate=torch.ones_like(ids,dtype=torch.float);pitch=rate.clone()
 t=torch.zeros_like(ids);f=None
 if s.endswith('?'):
  t[:,1:-1]=2;f=torch.zeros_like(t);f[:,4:11]=3
 for i,c in enumerate(s):
  if c.isalpha():
   pos=i/(len(s)-1);rate[:,i+1]=r;pitch[:,i+1]=p*(1+e*(.4-pos-.38*max(0,(pos-.62)/.38)))
   if i==len(s)-2:rate[:,i+1]*=.88
 x=m(ids,torch.tensor([speaker]),24000,None,rate,pitch,None,None,'cpu',-1,False,t,f,None)[0].flatten().numpy()
 return resample_poly(x,147,160).astype('f')

from metrics import *
from scipy.signal import stft,istft
from scipy.ndimage import gaussian_filter
vc=net('colour')
def soft(x,slot):
 S=spec(np.pad(x,(5120,5120+(-len(x))%256)))
 source=np.array(pack['bases'][0],'f').reshape(1,256,1)
 target=np.array(pack['vectors'][slot],'f').reshape(1,256,1)
 y=vc.run(None,dict(spec=S,source=source,target=.74*target+.26*source,noise=np.random.default_rng(321).standard_normal((1,192,S.shape[2])).astype('f')))[0].ravel()[5120:5120+len(x)]

 def energy(a):return (a[:len(a)//220*220].reshape(-1,220)**2).sum(1)
 a,b=energy(x),energy(y)
 v=np.clip((.25*energy(np.diff(x,prepend=x[0]))/(a+1e-9)-.088)/.19,0,1)*np.clip(.9*np.sqrt(a*b.mean()/a.mean()/(b+1e-10))-1,0,.72)
 v[(a<a.mean()*.0025)|(b<b.mean()*.0008)]=0
 y*=1+np.interp(np.arange(len(y)),np.arange(len(v))*220+110,np.convolve(v,[.2,.6,.2],'same'),left=0,right=0)
 return y
def alternatives(x,y):
 def fft(a):return stft(a,R,nperseg=1024,noverlap=768)[2]
 def inv(a):return istft(a,R,nperseg=1024,noverlap=768)[1][:len(x)]
 X,Y=fft(x),fft(y)
 def env(a):return np.sqrt(gaussian_filter(abs(a)**2,(6,2))+1e-10)
 ex,ey=env(X),env(Y)
 power=np.sum(abs(X)**2,axis=0)
 upper=np.sum(abs(X[120:])**2,axis=0)
 mask=gaussian_filter1d(np.clip((upper/(power+1e-9)-.14)*3,0,1)*(power>power.max()*.0003),.85)
 restored=inv(Y*(1-mask)+X*mask)
 alt=inv(X*np.clip(ey/ex,.45,2.2)**(.75*(1-mask)))
 return restored,alt
def features(x):
 hz=pm.Sound(x,R).to_pitch_ac(time_step=.01,pitch_floor=65,pitch_ceiling=295).selected_array['frequency']
 power=np.sqrt(np.mean(x[:len(x)//220*220].reshape(-1,220)**2,axis=1))
 return hz,power

from parselmouth.praat import call
from recog import rec
slot=1;actor=speaker=0
x=run(phrases[4],.95,.89,.08)
y=convert(x);mild=soft(x,1)
f0,rx=features(x)
def contour(y):
 # map only shared voiced frames, with speaker-relative pitch at phrase level
 hz,ry=features(y)
 valid=(hz>0)&(f0>0)
 ratio=np.median(hz[valid]/f0[valid])
 sound=pm.Sound(y,R)
 manip=call(sound,"To Manipulation",.01,65,295)
 tier=call("Create PitchTier","corrected",0,sound.duration)
 times=pm.Sound(y,R).to_pitch_ac(time_step=.01,pitch_floor=65,pitch_ceiling=295).xs()
 for i in np.flatnonzero(hz>0):
  h=hz[i]
  if valid[i]:h*=np.clip(f0[i]*ratio/h,.86,1.16)**.85
  call(tier,"Add point",times[i],h)
 call([tier,manip],"Replace pitch tier")
 wave=call(manip,"Get resynthesis (overlap-add)").values[0].copy()
 return alternatives(x,wave)[0][:len(x)].astype('f')
other=contour(y)
items=[x,y,mild,other];out=[]
for i,z in enumerate(items):
 h,p=features(z);v=(h>0)&(f0>0)
 r=12*np.log2(h[v]/f0[v])
 print(i,len(z),np.round([np.median(abs(r)),np.median(abs(r-np.median(r))),np.mean((h>0)!=(f0>0)),np.corrcoef(rx,p)[0,1],cos(embed(z),pack['vectors'][slot])],3),rec(z),flush=True)
 out.extend([z*.04/np.sqrt(np.mean(z*z)),np.zeros(R//2)])
z=np.concatenate(out);sf.write('lab-four.wav',z/max(1,np.max(abs(z))*1.03),R)
