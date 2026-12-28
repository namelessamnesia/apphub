from segment import *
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
@torch.inference_mode()
def predict(x,B,bh,bv):
 X=feats(x)
 h,v=track(x,len(X))
 sims=torch.nn.functional.normalize(X) @ torch.nn.functional.normalize(B).T
 scores,idx=sims.topk(18,dim=1)
 err=(h[:,None]-bh[idx]).abs().clamp(max=6)
 scores-=.055*(bv[idx]!=v[:,None])+.006*err*(bv[idx]&v[:,None])
 idx=torch.gather(idx,1,scores.topk(4,dim=1).indices)
 target=B[idx].mean(1)
 # Retain additional original phonetic context on unvoiced frames and transitions.
 w=torch.where(v,.16,.40)[:,None]
 features=target*(1-w)+X*w
 y=g(features[None]).squeeze().numpy()
 return resample_poly(y,441,320).astype('f')
pack=json.load(open("Nocturne-six.nvoice"))
for i in range(6):
 wav=np.load(f'set{i}.npz')['wav'][:-2][:10]
 parts=[feats(y) for y in wav]
 bank=torch.cat(parts)
 bh,bv=[torch.cat(a) for a in zip(*(track(y,len(part)) for y,part in zip(wav,parts)))]
 for n in range(3):
  x=np.load(f"signal{pack['defaults'][i]}{n}.npz")['x']
  z=predict(x,bank,bh,bv)
  np.save(f'hybrid{i}{n}.npy',z)
 print(i,flush=True)

