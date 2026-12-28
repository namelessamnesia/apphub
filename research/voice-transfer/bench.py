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
for slot in [3,1,0,2,4,5]:
 actor=pack['defaults'][slot];clips=[[] for _ in range(4)]
 for n in range(3):
  q=np.load(f'signal{actor}{n}.npz');x=q['x'];s=words(str(q['s']))
  y=np.load(f'base{actor}{n}{slot}.npy');p=np.load(f'protected{slot}{n}.npz')
  kn=f'knn{slot}{n}.npy'
  for k,z in enumerate([x,y,p['z'],np.load(kn)]):
   clips[k].append(z);guess=rec(z)
   data.append([slot,n,k,*compare(x,z),dist(s,words(guess)),len(s),len(z)-len(x)])
   print(slot,n,k,guess,flush=True)
 for k in range(4):
  z=np.concatenate(clips[k]);v=voice(resample_poly(z,320,441));a=anchors@v
  print('identity',slot,k,round(a[slot],3),a.argmax(),flush=True)
a=np.array(data)
for k in range(4):
 b=a[a[:,2]==k]
 print('SUMMARY',k,np.median(b[:,3:5],axis=0),b[:,5:7].sum(0),np.max(abs(b[:,7])))

