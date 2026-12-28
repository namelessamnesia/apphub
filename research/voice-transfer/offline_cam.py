"""Offline single-model CAM++ evaluation using ONNX data and PyTorch ops."""
import numpy as np
import torch
import torch.nn.functional as F
import onnx
import kaldi_native_fbank as knf
from scipy.signal import resample_poly
torch.set_num_threads(2)
graph=onnx.load('speaker.onnx').graph
def tensor(t):
    return torch.from_numpy(onnx.numpy_helper.to_array(t).copy())
weights={t.name:tensor(t) for t in graph.initializer}
steps=[]
for node in graph.node:
    opts={a.name:onnx.helper.get_attribute_value(a) for a in node.attribute}
    if node.op_type=='Constant':
        weights[node.output[0]]=tensor(opts['value'])
    else:
        steps.append((node.op_type,node.input,node.output[0],opts))
def evaluate(op,args,o):
    x,*other=args
    if op=='Transpose': return x.permute(o['perm'])
    if op=='Shape': return torch.tensor(list(x.shape))
    if op=='Unsqueeze': return x.unsqueeze(int(other[0].item()))
    if op=='Squeeze': return x.squeeze(int(other[0].item()))
    if op=='Conv':
        fn=F.conv2d if x.ndim==4 else F.conv1d
        return fn(x,*other,stride=o['strides'],padding=o['pads'][:x.ndim-2],dilation=o['dilations'],groups=o['group'])
    if op=='Relu': return x.relu()
    if op=='Add': return x+other[0]
    if op=='Mul': return x*other[0]
    if op=='Gather': return x[other[0]]
    if op=='Concat': return torch.cat(args,dim=o['axis'])
    if op=='Reshape': return x.reshape(other[0].tolist())
    if op=='BatchNormalization':
        w,b,m,v=other
        return F.batch_norm(x,m,v,w,b,eps=o['epsilon'])
    if op=='ReduceMean': return x.mean(dim=o['axes'],keepdim=bool(o['keepdims']))
    if op=='AveragePool': return F.avg_pool1d(x,o['kernel_shape'],o['strides'],ceil_mode=True,count_include_pad=False)
    if op=='ConstantOfShape': return torch.full(x.tolist(),tensor(o['value']).item())
    if op=='Equal': return x==other[0]
    if op=='Where': return torch.where(x,*other)
    if op=='Expand': return x.expand(other[0].tolist())
    if op=='Slice':
        a,b,axis,step=[int(z.item()) for z in other]
        key=[slice(None)]*x.ndim
        key[axis]=slice(a,b,step)
        return x[tuple(key)]
    if op=='Sigmoid': return x.sigmoid()
    if op=='ReduceProd': return x.prod()
    if op=='Sub': return x-other[0]
    if op=='Div': return x/other[0]
    if op=='Cast': return x.float()
    if op=='Sqrt': return x.sqrt()
    raise ValueError(op)
@torch.inference_mode()
def speaker(z):
    cfg=knf.FbankOptions()
    cfg.frame_opts.dither=0
    cfg.frame_opts.snip_edges=False
    cfg.mel_opts.high_freq=-400
    cfg.mel_opts.num_bins=80
    extractor=knf.OnlineFbank(cfg)
    extractor.accept_waveform(16000,resample_poly(z,320,441).tolist())
    extractor.input_finished()
    x=torch.from_numpy(np.stack([extractor.get_frame(i) for i in range(extractor.num_frames_ready)]))
    vals=dict(weights,x=(x-x.mean(0))[None])
    for op,inputs,name,o in steps:
        vals[name]=evaluate(op,[vals[k] for k in inputs],o)
    y=vals[graph.output[0].name].flatten().numpy()
    return y/np.linalg.norm(y)
if __name__=='__main__':
    for i in range(6):
        s=np.load(f'set{i}.npz')
        print(i,speaker(s['wav'][-1])@s['v'][-1],flush=True)

