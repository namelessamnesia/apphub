import numpy as np,json
from scipy.signal import resample_poly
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

