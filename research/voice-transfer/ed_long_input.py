from metrics import *
import torch
torch.set_num_threads(2)
m=torch.jit.load('assets/silero/ru.ptl',map_location='cpu').eval()
chars=json.load(open('assets/silero/ru.json'))['chars']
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

new=['когд+а на пл+ощади проб+ило д+евять, он останов+ился у витр+ины, пров+ерил карм+аны и т+олько тогд+а п+онял, что ост+авил св+ой бил+ет на скамь+е у вх+ода в п+арк.']
for actor,speaker in [(1,3),(0,0)]:
 for n,s in enumerate(new,8):
  x,d=run(s,.95,1,.04)
  np.savez(f'signal{actor}{n}.npz',x=x,d=d,s='|'+s+'~')
  print(actor,n,len(x)/22050,flush=True)
