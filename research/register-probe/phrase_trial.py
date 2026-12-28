from metrics import *
import torch
torch.set_num_threads(2)
m=torch.jit.load('assets/silero/ru.ptl',map_location='cpu').eval()
chars=json.load(open('assets/silero/ru.json'))['chars']
vc=net('colour')
def convert(x):
 S=spec(np.pad(x,(5120,5120+(-len(x))%256)))
 y=vc.run(None,dict(spec=S,source=np.array(pack['bases'][actor!=0 and 1 or 0],'f').reshape(1,256,1),target=np.array(pack['vectors'][slot],'f').reshape(1,256,1),noise=np.random.default_rng(321).standard_normal((1,192,S.shape[2])).astype('f')))[0].ravel()[5120:5120+len(x)]
 def energy(a):return (a[:len(a)//220*220].reshape(-1,220)**2).sum(1)
 a,b=energy(x),energy(y)
 v=np.clip((.25*energy(np.diff(x,prepend=x[0]))/(a+1e-9)-.088)/.19,0,1)*np.clip(.9*np.sqrt(a*b.mean()/a.mean()/(b+1e-10))-1,0,.72)
 v[(a<a.mean()*.0025)|(b<b.mean()*.0008)]=0
 y*=1+np.interp(np.arange(len(y)),np.arange(len(v))*220+110,np.convolve(v,[.2,.6,.2],'same'),left=0,right=0)
 old=y.copy()
 sharp=energy(np.diff(x,prepend=x[0]))/(a+1e-9)
 b=energy(y)
 u=np.clip((sharp-.18)/.34,0,1)*np.clip(.78*np.sqrt(a*b.mean()/a.mean()/(b+1e-10))-1,0,[.3,.5,.55][slot])
 u[(a<a.mean()*.001)|(b<b.mean()*.00025)|(np.arange(len(a))<len(a)-60)]=0
 y*=1+np.interp(np.arange(len(y)),np.arange(len(u))*220+110,np.convolve(u,[.2,.6,.2],'same'),left=0,right=0)
 return y,old
phrases=['за окн+ом м+едленно г+аснет св+ет.','ты сл+ышишь ш+орох у двер+и?','он п+однял л+ист, закр+ыл блокн+от и в+ыключил св+ет.','из +окон стар+инного з+амка б+ыло в+идно, как ст+орож запир+ает дверн+ой зам+ок.','когд+а посл+едний п+оезд скр+ылся за повор+отом, я ост+ался на пуст+ой платф+орме и вдр+уг зам+етил, что в окн+е деж+урного вс+ё ещ+ё гор+ит св+ет.']
@torch.inference_mode()
def run(s,r,p,e,actor=0,focus=4):
 ids=torch.tensor([[chars[c] for c in '|'+s+'~']])
 rate=torch.ones_like(ids,dtype=torch.float);pitch=rate.clone()
 t=torch.zeros_like(ids);f=None
 if s.endswith('?'):
  t[:,1:-1]=2;f=torch.zeros_like(t);f[:,focus:focus+7]=3
 for i,c in enumerate(s):
  if c.isalpha():
   pos=i/(len(s)-1);rate[:,i+1]=r;pitch[:,i+1]=p*(1+e*(.4-pos-.38*max(0,(pos-.62)/.38)))
   if i==len(s)-2:rate[:,i+1]*=.88
 import re
 for clause in re.finditer(r'[^,;:.?!]+[,;:.?!]?',s):
  a,b=clause.span();acc=[i for i in range(a,b) if s[i]=='ё' or i>a and s[i-1]=='+']
  if not acc:continue
  for i in range(a,b):
   if not s[i].isalpha():continue
   j=i+1
   def w(k):return max(0,1-abs(i-k)/4)
   turn=1 if s[b-1] in ',;:' else (-.22 if s[b-1]=='?' else -.68)
   pitch[0,j]=(pitch[0,j]*(1+amount*((w(acc[0]) if len(acc)>1 else 0)+turn*w(acc[-1])))).clamp(.75,1.3)
   rate[0,j]=(rate[0,j]*(1-hold*w(acc[-1]))).clamp(.70,1.35)
 x,d=m(ids,torch.tensor([actor]),24000,None,rate,pitch,None,None,'cpu',-1,False,t,f,None);x=x.flatten().numpy();d=d.flatten().numpy();assert len(d)==len(s)+2 and d.sum()*300==len(x)
 return resample_poly(x,147,160).astype('f'),d

for slot,actor,r,p,e in [(1,0,.95,.89,.08),(0,3,.81,1.15,.10),(2,0,.95,.92,.10)]:
 for n,s in enumerate(phrases+['ты сл+ышишь ш+орох у двер+и?','ты сл+ышишь ш+орох у двер+и.','мы ост+ались д+ома, а он+и осмотр+ели дом+а.','подожд+и, сказ+ал он. ты в+идишь св+ет?']):
  amount,hold=[(.12,.14),(.105,.145),(.09,.115)][slot]
  x,d=run(s,r,p,e,actor,12 if n==5 else 4)
  y,old=convert(x)
  np.savez(f'private/test{slot}_{n}.npz',x=x,d=d,y=y,old=old)
  print(slot,n,flush=True)
