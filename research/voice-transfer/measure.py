import os,json,numpy as np
from guard2 import pitch
from recog import rec
import re
from scipy.signal import resample_poly
from offline_cam import speaker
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


def tail(x,y):
    # Compare the high band in the last 120 ms of active source speech.
    def bands(z):
        z=np.pad(z,(0,(-len(z))%220)).reshape(-1,220)
        p=np.abs(np.fft.rfft(z*np.hanning(220)))**2
        return p.sum(1),p[:,28:75].sum(1)
    a,b=bands(x)
    c,d=bands(np.pad(y[:len(x)],(0,max(0,len(x)-len(y)))))
    end=np.where(a>a.max()*.001)[0][-1]+1
    region=slice(max(end-12,0),end)
    def db(u,v):
        return 10*np.log10((v[region].sum()+1.e-10)/(u.sum()+1.e-10))
    return abs(db(a,b)-db(c,d))

def test(slot,start):
    actor=pack['defaults'][slot]
    paths=['B','D'] if start else ['A','B','C','D']
    clips={k:[] for k in paths}
    for n in range(start,start+3):
        q=np.load(f'signal{actor}{n}.npz')
        x=q['x']
        s=words(str(q['s']))
        files=dict(A=f'base{actor}{n}{slot}',B=f'knn{slot}{n}',C=f'hybrid{slot}{n}',D=f'adapt{slot}{n}')
        for k in ['S']+paths:
            z=x if k=='S' else np.load(files[k]+'.npy')
            if k!='S': clips[k].append(z)
            guess=words(rec(z))
            print('row',slot,n,k,*compare(x,z),tail(x,z),dist(s,guess),len(s),int(guess[-1:]!=s[-1:]),flush=True)
    for k in paths:
        scores=anchors@speaker(np.concatenate(clips[k]))
        print('cam',slot,start,k,scores.argmax(),round(scores[slot],4),flush=True)

if __name__=='__main__':
    for i in range(6):
        s=np.load(f'set{i}.npz')
        score=speaker(s['wav'][-1])@s['v'][-1]
        print('check',i,score,flush=True)
        assert score>.999
    for i in range(6):
        for n in [0,3]:
            test(i,n)

