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
phrases=['за окн+ом м+едленно г+аснет св+ет.','ты сл+ышишь +этот ш+орох?','он п+однял л+ист, закр+ыл блокн+от и в+ыключил св+ет.','из +окон стар+инного з+амка б+ыло в+идно, как ст+орож запир+ает дверн+ой зам+ок.','когд+а посл+едний п+оезд скр+ылся за повор+отом, я ост+ался на пуст+ой платф+орме и вдр+уг зам+етил, что в окн+е деж+урного вс+ё ещ+ё гор+ит св+ет.']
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

from recog import rec
items=[(1,'ты сл+ышишь +этот ш+орох?',.29),(0,'л+ена ост+ановилась и посмотр+ела на бр+ата.',.39),(3,'+это в+етер. я сейч+ас закр+ою окн+о.',.34),(1,'подожд+и. там кт+о-то стуч+ит.',.25)]
output=[]
for speaker,s,pause in items:
 x=run(s,.95,1,.04)
 frames=np.sqrt(np.mean(x[:len(x)//220*220].reshape(-1,220)**2,1))
 ii=np.flatnonzero(frames>frames.max()*.012)
 x=x[max(0,(ii[0]-3)*220):(ii[-1]+6)*220].copy()
 fade=np.linspace(0,1,90)
 x[:90]*=fade;x[-90:]*=fade[::-1]
 x*=.056/np.sqrt(np.mean(x*x))
 print(speaker,rec(x),len(x)/R,20*np.log10(np.max(abs(x))),flush=True)
 output.extend([x,np.zeros(round(pause*R))])
z=np.concatenate(output)
sf.write('roles.wav',z/max(1,np.max(abs(z))*1.03),R)
