from ed import *
from guard2 import pitch
from scipy.signal import resample_poly
def track(x,n):
 t,h=pitch(x);u=(np.arange(n)+.5)*.02
 a=np.interp(u,t,h)
 return torch.tensor(np.where(a>60,12*np.log2(np.maximum(60,a)/np.median(h[h>0])),0),dtype=torch.float32),torch.tensor(a>60)

from offline_cam import speaker
from recog import rec
from guard2 import pitch
import json,re,soundfile as sf
R=22050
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


def rate(x,fr,to):
    cutoff=.93*min(1.,to/fr)
    t=np.arange(len(x)*to//fr)*fr
    k=np.arange(32)
    u=k[None,:]-15-np.arange(256)[:,None]/256
    kernel=cutoff*np.sinc(cutoff*u)*(.5+.5*np.cos(np.pi*u/16))
    kernel=(kernel/kernel.sum(1)[:,None]).astype('f')
    return (x[(t[:,None]//to-15+k).clip(0,len(x)-1)]*kernel[t%to*256//to]).sum(1)
def shape(x,y):
    def env(x):
        s=(np.pad(x,(0,(-len(x))%160)).reshape(-1,160)**2).sum(1)
        z=np.sqrt(np.convolve(np.pad(s,4,mode='edge'),[.002,.018,.089,.232,.318,.232,.089,.018,.002],'valid')+1.e-8)
        return z/z.max()
    gain=np.clip(((env(x)+.001)/(env(y)+.001))**.58,.25,1.6)
    return (y*np.interp(np.arange(len(x)),np.arange(len(gain))*160+80,gain)).astype('f')
@torch.inference_mode()
def render(fresh):
    ed=ED().eval()
    out=[]; logs=[]
    for i,actor in enumerate(pack['defaults']):
        data=torch.from_numpy(np.fromfile(f'slot{i}.bin','<f4'))
        p=data[:20480].view(20,1024)
        b=data[20480:].view(-1,1026)
        group=[[],[]]
        for n in (range(6,8) if fresh else range(3,6)):
            q=np.load(f'signal{actor}{n}.npz')
            x=q['x']; s=words(str(q['s']))
            a=rate(x,R,16000)
            audio=torch.from_numpy(np.pad(a,(0,960)))
            X=net.extract_features(audio[None],output_layer=6,ret_layer_results=False)[0][0]
            z=(X[:,p[0].long()]-p[2]).reshape(-1,64,16).transpose(0,1)
            Y=((z@p[4:].reshape(64,16,16)).transpose(0,1).reshape(-1,1024)+p[3])[:,p[1].long()]
            sim=F.normalize(.45*X+.55*Y)@F.normalize(b[:,:1024]).T
            nearest=b[sim.topk(4,dim=1).indices,:1024].mean(1)
            _,voiced=track(x,len(X))
            w=torch.where(voiced,.42,.68)[:,None]
            h,v=prosody(audio,len(X))
            for k,Z in enumerate([nearest*(1-w)+Y*w,mix(X,Y,b,h,v)]):
                z=g(Z[None]).flatten().numpy()[:len(a)]
                y=rate(shape(a,z),16000,R)
                y=np.pad(y,(0,len(x)-len(y)))
                np.save(f'new{i}{n}{k}.npy',y)
                group[k].append(y)
                guess=words(rec(y))
                row=[*compare(x,y),tail(x,y),dist(s,guess),len(s),int(guess[-1:]!=s[-1:])]
                print(i,n,k,np.round(row,3),flush=True)
                logs.append(row)
                if n==(7 if fresh else 3):
                    out.extend([y*.045/np.sqrt(np.mean(y*y)),np.zeros(int(.45*R))])
        print('anchor',i,[(int(t.argmax()),round(t[i],3)) for t in [anchors@speaker(np.concatenate(c)) for c in group]],flush=True)
        out.append(np.zeros(int(.7*R)))
    for k in range(2):
        M=np.array(logs[k::2])
        print(k,np.median(M[:,:3],axis=0),M[:,3:].sum(0))
    z=np.concatenate(out)
    sf.write('ED-long.wav' if fresh else 'ED-pairs.wav',z/max(1,abs(z).max()*1.02),R)
if __name__=='__main__':
    import sys
    render('--fresh' in sys.argv)
