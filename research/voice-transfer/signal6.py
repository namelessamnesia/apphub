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
 x,d=m(ids,torch.tensor([speaker]),24000,None,rate,pitch,None,None,'cpu',-1,False,t,f,None);x=x.flatten().numpy();d=d.flatten().numpy()
 return resample_poly(x,147,160).astype('f'),d

pack=json.load(open('Nocturne-six.nvoice'))
new=['с п+олки уп+ал т+онкий л+ист.','ты сл+ышишь, как шурш+ит кам+ыш?','пок+а к+атер огиб+ал +остров, смотр+итель погас+ил св+ет, спр+ятал ключ и спуст+ился к вод+е.']
for actor,speaker in [(0,0),(1,3)]:
 for n,s in enumerate(new):
  x,d=run(s,.95,1,.04)
  np.savez(f'signal{actor}{n}.npz',x=x,d=d,s='|'+s+'~')
  print(actor,n,len(x),flush=True)
  for slot in range(6):
   y=convert(x)
   np.save(f'base{actor}{n}{slot}.npy',y)


