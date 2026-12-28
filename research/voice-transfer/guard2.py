from metrics import *
from scipy.ndimage import minimum_filter1d
def pitch(x):
 a=pm.Sound(x,R).to_pitch_ac(time_step=.005,pitch_floor=65,pitch_ceiling=300)
 return a.xs(),a.selected_array['frequency']
def protect(x,y,s,d):
 # Move phase only inside stable vowels, pinned at both ends.
 time,h=pitch(y);_,f=pitch(x)
 both=(h>0)&(f>0)
 shift=np.median(np.log(h[both]/f[both]))
 err=np.zeros_like(h);err[both]=np.log(f[both]/h[both])+shift
 ok=both & (np.abs(err)<.22)
 ok=minimum_filter1d(ok.astype(int),size=5)>0
 t=np.arange(len(y))/R
 valid=np.interp(t,time,ok.astype(float))>.99
 out=y.copy();touched=np.zeros(len(x),bool)
 edges=np.round(np.r_[0,d.cumsum()]*R/80).astype(int)
 for j,c in enumerate(s):
  if c not in 'аеёиоуыэюя':continue
  if j>=s.rfind(' '):continue
  a=edges[j]+int(.012*R);b=edges[j+1]-int(.012*R)
  if b-a<.044*R or not valid[a:b].all() or np.mean(np.diff(y[a:b])**2)>.16*np.mean(y[a:b]**2):continue
  w=np.hanning(b-a)**.5
  delta=np.interp(t[a:b],time,err)
  delta=.70*w*(delta-np.average(delta,weights=w))
  off=np.cumsum(delta)
  off/=max(1,np.max(abs(delta))/.07,np.max(abs(off))/(R*.0015))
  if np.max(abs(off))<.35:continue
  u=np.arange(a,b)
  out[a:b]=np.interp(u+off,u,y[a:b])
  touched[a:b]=True
 assert np.array_equal(out[~touched],y[~touched])
 return out,touched
if __name__=='__main__':
 pack=json.load(open('Nocturne-six.nvoice'))
 for slot in range(6):
  actor=pack['defaults'][slot]
  for n in range(3):
   q=np.load(f'signal{actor}{n}.npz');x=q['x'];y=np.load(f'base{actor}{n}{slot}.npy')
   z,m=protect(x,y,str(q['s']),q['d'])
   edge=round(sum(q['d'][:str(q['s']).rfind(' ')])*R/80)
   assert 0<edge<len(y) and np.array_equal(y[edge:],z[edge:])
   np.savez(f'protected{slot}{n}.npz',z=z,m=m)
   print(slot,n,round(m.mean()*100,2))

