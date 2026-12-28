from metrics import *
import torch
torch.set_num_threads(2)
m=torch.jit.load('assets/silero/ru.ptl',map_location='cpu').eval()
chars=json.load(open('assets/silero/ru.json'))['chars']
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
 x,d=m(ids,torch.tensor([actor]),24000,None,rate,pitch,None,None,'cpu',-1,False,t,f,None);x=x.flatten().numpy();d=d.flatten().numpy();assert len(d)==len(s)+2 and d.sum()*300==len(x)
 return resample_poly(x,147,160).astype('f'),d

for slot,actor,r,p,e in [(1,0,.95,.89,.08),(0,3,.81,1.15,.10),(2,0,.95,.92,.10)]:
 for n,s in enumerate(phrases+['ты сл+ышишь ш+орох у двер+и?','ты сл+ышишь ш+орох у двер+и.','мы ост+ались д+ома, а он+и осмотр+ели дом+а.','подожд+и, сказ+ал он. ты в+идишь св+ет?']):
  for k,a,b in [('B',1,.04),('D',p,e)]:
   x,d=run(s,r,a,b,actor,12 if n==5 else 4)
   np.savez(f'private/measure{slot}{k}{n}.npz',x=x,d=d,s='|'+s+'~')
  print(slot,n,flush=True)
