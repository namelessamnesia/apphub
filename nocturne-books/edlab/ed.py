"""Portable E+D inference. Export contains only public model parameters."""
from adaptive import torch, net, g, np
from torch import nn
import torch.nn.functional as F

def prosody(audio, frames):
    # 40 ms analysis, 20 ms frame centres. Decimate after low-pass pooling.
    y=F.avg_pool1d(audio.reshape(1,1,-1),4,4).flatten()
    offsets=torch.arange(frames).unsqueeze(1)*80+torch.arange(160)
    windows=F.pad(y,(40,80))[offsets]
    windows=windows-windows.mean(1,keepdim=True)
    lags=torch.arange(13,64)[:,None]+torch.arange(96)
    a=windows[:,None,:96]
    b=windows[:,lags]
    corr=(a*b).sum(2)/((a*a).sum(2)*(b*b).sum(2)+1.e-12).sqrt()
    peak,idx=corr.max(1)
    voiced=(peak>.52)&(windows.square().mean(1)>1.e-6)
    pitch=-torch.log(idx.float()+13)*17.31234
    return (pitch-(pitch*voiced).sum()/voiced.float().sum().clamp_min(1)).clamp(-10,10),voiced

def mix(x,y,bank,h,v):
    key=bank[:,:1024]
    sims=F.normalize(.45*x+.55*y)@F.normalize(key).T
    both=v[:,None] & (bank[:,1025]>.5)
    # Context and relative pitch modify retrieval, never the waveform clock.
    prev=F.pad(sims[:-1,:-1],(1,0,1,0))
    nxt=F.pad(sims[1:,1:],(0,1,0,1))
    score=sims+.09*(prev+nxt)-.06*(v[:,None]!=(bank[:,1025]>.5)).float()
    score=score-.008*(h[:,None]-bank[:,1024]).abs().clamp_max(5)*both.float()
    ids=score.topk(4,dim=1).indices
    nearest=key[ids].mean(1)
    change=F.pad(1-(F.normalize(x[1:])*F.normalize(x[:-1])).sum(1),(1,0))
    # Retain E's mapped features and borrow D's source anchor near consonants.
    risk=(.42*change).clamp(0,.18)
    source=torch.where(v,.035,.27)+risk
    weight=torch.where(v,.42,.68)
    target=nearest*(1-weight[:,None])+y*weight[:,None]
    return target+(x-target)*source[:,None]

class ED(nn.Module):
    def __init__(self):
        super().__init__()
        self.enc=net
        self.dec=g
    def forward(self,audio,bank,params):
        x=self.enc.extract_features(audio[None],output_layer=6,ret_layer_results=False)[0][0]
        order=params[0].long()
        inverse=params[1].long()
        z=(x[:,order]-params[2]).reshape(-1,64,16).transpose(0,1)
        z=z@params[4:].reshape(64,16,16)
        y=(z.transpose(0,1).reshape(-1,1024)+params[3])[:,inverse]
        h,v=prosody(audio,x.shape[0])
        return self.dec(mix(x,y,bank,h,v)[None]).flatten()
if __name__=='__main__':
    torch.manual_seed(42)
    sample=torch.randn(16000)
    bank=torch.randn(200,1026)
    params=torch.zeros(20,1024)
    params[:2]=torch.arange(1024)
    torch.onnx.export(ED().eval(),(sample,bank,params),'ed.onnx',
        input_names=['audio','bank','params'],output_names=['pcm'],opset_version=17,
        dynamic_axes={'audio':{0:'samples'},'bank':{0:'windows'},'pcm':{0:'output_samples'}})
