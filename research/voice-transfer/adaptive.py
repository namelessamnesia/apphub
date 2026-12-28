from metrics import *
import torch,time,sys
sys.path.insert(0,"knn/knn-vc-master")
from wavlm.WavLM import WavLM,WavLMConfig
from hifigan.models import Generator
from hifigan.utils import AttrDict
torch.set_num_threads(3)
g=Generator(AttrDict(json.load(open("knn/knn-vc-master/hifigan/config_v1_wavlm.json"))))
g.load_state_dict(torch.load("knn/prematch_g_02500000.pt",map_location='cpu',weights_only=True)['generator'])
g.eval();g.remove_weight_norm()
q=torch.load("knn/WavLM-Large.pt",map_location='cpu',weights_only=True,mmap=True)
cfg=WavLMConfig(q['cfg']);cfg.encoder_layers=6
net=WavLM(cfg)
res=net.load_state_dict(q['model'],strict=False);assert len(res.missing_keys)==0
del q
net.eval()
@torch.inference_mode()
def feats(x):
 y=resample_poly(x,320,441).astype('f')
 return net.extract_features(torch.from_numpy(y)[None],output_layer=6,ret_layer_results=False)[0][0]

from guard2 import pitch
def track(x,n):
 t,h=pitch(x);u=(np.arange(n)+.5)*.02
 a=np.interp(u,t,h)
 return torch.tensor(np.where(a>60,12*np.log2(np.maximum(60,a)/np.median(h[h>0])),0),dtype=torch.float32),torch.tensor(a>60)
def adaptive(X, bank, track_x, track_b):
    h,v = track_x
    bh,bv = track_b
    norm = torch.nn.functional.normalize
    sim = norm(X) @ norm(bank).T
    # Reward phonetic neighbourhoods, without wrapping at segment edges.
    context = sim.clone()
    for offset in (-2,-1,1,2):
        i,j=max(0,-offset), max(0,offset)
        context[i:len(X)-j,i:len(bank)-j] += .14*sim[j:len(X)-i,j:len(bank)-i]
    context -= .09*(v[:,None]!=bv) + .013*(h[:,None]-bh).abs().clamp(max=5)*(v[:,None]&bv)
    idx = context.topk(4,dim=1).indices
    target = bank[idx].mean(1)
    # At unreliable matches and rapid changes, retain more source articulation.
    confidence = sim.gather(1,idx).mean(1)
    rapid = torch.cat((torch.zeros(1),1-(norm(X[1:])*norm(X[:-1])).sum(1)))
    risk = ((confidence.median()-confidence)*3).clamp(0,.30)
    weight = (torch.where(v,.24,.51)+risk+.5*rapid).clamp(max=.82)
    delta = (target-X)*(1-weight[:,None])
    smooth = delta.clone()
    smooth[1:-1] = .20*delta[:-2]+.60*delta[1:-1]+.20*delta[2:]
    return X+smooth

def envelope(x,y):
    # Preserve the input clock, including the fractional frame at the end.
    y=np.pad(y[:len(x)],(0,max(0,len(x)-len(y))))
    def env(z):
        a=np.pad(z,(0,(-len(z))%220)).reshape(-1,220)
        return np.sqrt(gaussian_filter1d((a*a).mean(1),1.25)+1.e-10)
    a,b=env(x),env(y)
    gain=np.clip(((a/a.max()+.001)/(b/b.max()+.001))**.58,.25,1.60)
    return (y*np.interp(np.arange(len(x)),np.arange(len(a))*220+110,gain)).astype('f')

@torch.inference_mode()
def main():
    pack=json.load(open('Nocturne-six.nvoice'))
    cache={}
    for i,actor in enumerate(pack['defaults']):
        wav=np.load(f'set{i}.npz')['wav'][:-2][:10]
        parts=[feats(y) for y in wav]
        bank=torch.cat(parts)
        tracks=[torch.cat(a) for a in zip(*(track(y,len(part)) for y,part in zip(wav,parts)))]
        for n in range(6):
            x=np.load(f'signal{actor}{n}.npz')['x']
            if (actor,n) not in cache:
                cache[actor,n]=feats(x)
            X=cache[actor,n]
            if n>=3:
                sim=torch.nn.functional.normalize(X) @ torch.nn.functional.normalize(bank).T
                z=g(bank[sim.topk(4,dim=1).indices].mean(1)[None]).squeeze().numpy()
                np.save(f'knn{i}{n}.npy',resample_poly(z,441,320).astype('f'))
            Y=adaptive(X,bank,track(x,len(X)),tracks)
            z=g(Y[None]).squeeze().numpy()
            np.save(f'adapt{i}{n}.npy',envelope(x,resample_poly(z,441,320)))
            print(i,n,flush=True)

if __name__=='__main__':
    main()

