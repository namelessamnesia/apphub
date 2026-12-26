"""Export the fixed OpenVoice V2 timbre model, without downloading or reading anyone's recordings."""
from pathlib import Path
import shutil, sys, torch, numpy as np
from torch import nn
from torch.jit.mobile import _load_for_lite_interpreter

src, out = map(Path, sys.argv[1:3])
sys.path.insert(0, str(src))
from openvoice.models import SynthesizerTrn
torch.set_num_threads(2)
torch.manual_seed(123)
cfg = dict(spec_channels=513, n_vocab=0, n_speakers=0, zero_g=True, inter_channels=192, hidden_channels=192,
    filter_channels=768, n_heads=2, n_layers=6, kernel_size=3, p_dropout=0.1, resblock="1",
    resblock_kernel_sizes=[3,7,11], resblock_dilation_sizes=[[1,3,5]]*3, upsample_rates=[8,8,2,2],
    upsample_initial_channel=512, upsample_kernel_sizes=[16,16,4,4], gin_channels=256)
model = SynthesizerTrn(**cfg).eval()
state = torch.load(str(src/'weights.pth'), map_location="cpu", weights_only=True)
keys = model.load_state_dict(state["model"], strict=False)
print("weights",keys)
assert not keys.missing_keys
for m in model.modules():
    if hasattr(m,'weight_g'):
        nn.utils.remove_weight_norm(m)

class Timbre(nn.Module):
    def __init__(self):
        super().__init__()
        self.encoder=model.ref_enc
    def forward(self,spec):
        return self.encoder(spec.transpose(1,2).contiguous()).unsqueeze(-1)

class Render(nn.Module):
    def __init__(self):
        super().__init__()
        self.net=model
    def forward(self,spec,source,target,noise):
        # Single unpadded sentence. Supply noise explicitly for deterministic parity tests.
        enc=self.net.enc_q
        mask=torch.ones_like(spec[:,:1,:])
        blank=torch.zeros_like(source)
        post=enc.proj(enc.enc(enc.pre(spec),mask,g=blank))
        z=post[:,:192,:]+torch.exp(post[:,192:,:])*noise*.30
        z=self.net.flow(z,mask,g=source)
        z=self.net.flow(z,mask,g=target,reverse=True)
        return self.net.dec(z,g=blank)

def testargs(length,encode):
    x=(torch.rand(1,513,length)*2,)
    if encode:return x
    return x+(torch.randn(1,256,1)*.2,torch.randn(1,256,1)*.2,torch.randn(1,192,length))

out.mkdir(exist_ok=True,parents=True)
shutil.copyfile(src/'OPENVOICE.txt',out/'OPENVOICE.txt')
with torch.no_grad():
    for name,net,names in [('profile',Timbre(),['spec']),('colour',Render(),['spec','source','target','noise'])]:
        net.eval()
        enc=name=='profile'
        args=testargs(96,enc)
        graph=torch.jit.freeze(torch.jit.trace(net,args,check_trace=False))
        file=str(out/(name+'.ptl'))
        graph._save_for_lite_interpreter(file)
        lite=_load_for_lite_interpreter(file)
        args2=testargs(161,enc)
        ref=net(*args2).numpy()
        actual=lite(*args2).numpy()
        assert actual.size==(256 if enc else 161*256)
        np.testing.assert_allclose(actual,ref,atol=2e-4,rtol=5e-4)
        print('PASS Android', name,actual.shape,Path(file).stat().st_size,flush=True)
        if '--desktop' in sys.argv:
            import onnxruntime as ort
            dst=str(out/(name+'.onnx'))
            axes={'spec':{2:'time'}}
            if not enc:axes.update({'noise':{2:'time'},'result':{2:'samples'}})
            torch.onnx.export(net,args,dst,opset_version=17,do_constant_folding=True,input_names=names,
                output_names=['result'],dynamic_axes=axes)
            opts=ort.SessionOptions()
            opts.intra_op_num_threads=2
            ort_net=ort.InferenceSession(dst,opts,providers=['CPUExecutionProvider'])
            res=ort_net.run(None,dict(zip(names,[a.numpy() for a in args2])))[0]
            print('parity',np.abs(res-ref).max(), np.abs(res-ref).mean())
            np.testing.assert_allclose(res,ref,atol=2e-3,rtol=1e-3)
            print('PASS desktop',name,res.shape,flush=True)
