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
@torch.inference_mode()
def predict(x,B):
 t=time.monotonic()
 X=feats(x)
 sims=torch.nn.functional.normalize(X) @ torch.nn.functional.normalize(B).T
 h=B[sims.topk(4,dim=1).indices].mean(1)
 y=g(h[None]).squeeze().numpy()
 z=resample_poly(y,441,320).astype('f')
 print(len(x)/R,time.monotonic()-t,flush=True)
 return z
pack=json.load(open("Nocturne-six.nvoice"))
for i in [3,1,0,2,4,5]:
 w=np.load(f'set{i}.npz')['wav']
 bank=torch.cat([feats(y) for y in w[:-2][:10]])
 for n in [0,1,2]:
  x=np.load(f"signal{pack['defaults'][i]}{n}.npz")['x']
  z=predict(x,bank)
  np.save(f'knn{i}{n}.npy',z)

