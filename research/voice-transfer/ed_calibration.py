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

pack=json.load(open('Nocturne-six.nvoice'))
new=['с п+олки уп+ал т+онкий л+ист.','ты сл+ышишь, как шурш+ит кам+ыш?','пок+а к+атер огиб+ал +остров, смотр+итель погас+ил св+ет, спр+ятал ключ и спуст+ился к вод+е.']
new += ['гд+е тв+ой пл+ащ?','он откр+ыл блокн+от и прочит+ал всл+ух посл+еднюю стр+очку.','когд+а зат+их в+етер, мы в+ышли во дв+ор и усл+ышали, как под ног+ами хруст+ит сн+ег.']
new+=['подожд+и, ты пр+авда сл+ышал +этот ш+орох?','за посл+едним д+омом дорог+а сверн+ула в л+ес, и за ветв+ями сн+ова показ+ался м+ост.']
for actor,speaker in [(1,3),(0,0)]:
 for n,s in enumerate(new):
  x,d=run(s,.95,1,.04)
  np.savez(f'signal{actor}{n}.npz',x=x,d=d,s='|'+s+'~')
  print(actor,n,len(x),flush=True)
