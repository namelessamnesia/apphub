from segment import *
from guard2 import pitch
from recog import rec
import re,time
pack=json.load(open('Nocturne-six.nvoice'))
def unit(x):return x/np.linalg.norm(x)
anchors=np.array([unit(np.mean(np.load(f'set{i}.npz')['v'][-2:],0)) for i in range(6)])
def dist(a,b):
 t=list(range(len(b)+1))
 for i,w in enumerate(a):
  u=[i+1]
  for j,v in enumerate(b):u.append(min(t[j]+(v!=w),t[j+1]+1,u[-1]+1))
  t=u
 return t[-1]
def compare(x,z):
 _,h=pitch(z);_,f=pitch(x);m=min(len(h),len(f));h=h[:m];f=f[:m];v=(h>0)&(f>0)
 diff=12*np.log2(h[v]/f[v]);return [np.median(abs(diff-np.median(diff))),np.mean((h>0)!=(f>0))]
def words(s):return re.findall('[а-я]+',s.replace('ё','е').replace('+',''))

data=[]
for slot in range(6):
 actor=pack['defaults'][slot];arr=[]
 for n in range(3):
  q=np.load(f'signal{actor}{n}.npz');x=q['x'];s=words(str(q['s']))
  path=f'hybrid{slot}{n}.npy'
  z=np.load(path);arr.append(z);guess=rec(z)
  data.append([*compare(x,z),dist(s,words(guess)),len(s)])
  print(slot,n,guess,flush=True)
 a=anchors@voice(resample_poly(np.concatenate(arr),320,441))
 print("target",slot,a.argmax(),round(a[slot],3),flush=True)
data=np.array(data);print(np.median(data[:,:2],axis=0),data[:,2:].sum(0))
