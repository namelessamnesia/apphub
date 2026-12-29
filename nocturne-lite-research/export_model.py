import argparse, pathlib,inspect,torch
from piper_tts.train.vits.lightning import VitsModel
from piper_tts.train.checkpoint import allow_checkpoint_paths
def load_generator(checkpoint):
 allow_checkpoint_paths();x=torch.load(checkpoint,map_location='cpu',weights_only=True)
 keys=inspect.signature(VitsModel.__init__).parameters
 cfg={k:v for k,v in x['hyper_parameters'].items() if k in keys}
 cfg.update({'mos_metric':None,'use_mrd':False,'warmstart_ckpt':None,'vocoder_warmstart_ckpt':None})
 m=VitsModel(**cfg);state={k[len('model_g.'):]:v for k,v in x['state_dict'].items() if k.startswith('model_g.')}
 if not state:raise RuntimeError('No generator weights')
 m.model_g.load_state_dict(state,strict=True);g=m.model_g;g.eval();g.dec.remove_weight_norm()
 return g
def main():
 p=argparse.ArgumentParser();p.add_argument('checkpoint');p.add_argument('onnx');a=p.parse_args()
 torch.set_num_threads(2);torch.manual_seed(1234);g=load_generator(a.checkpoint)
 def forward(text,text_lengths,scales,sid=None):
  return g.infer(text,text_lengths,noise_scale=scales[0],length_scale=scales[1],noise_scale_w=scales[2],sid=sid)[0].unsqueeze(1)
 g.forward=forward
 seq=torch.randint(0,g.n_vocab,(1,50),dtype=torch.long);lens=torch.LongTensor([50]);scales=torch.FloatTensor([.5,1.,.333])
 with torch.no_grad():
  torch.onnx.export(g,(seq,lens,scales,None),a.onnx,opset_version=15,input_names=['input','input_lengths','scales','sid'],output_names=['output'],dynamic_axes={'input':{0:'batch_size',1:'phonemes'},'input_lengths':{0:'batch_size'},'output':{0:'batch_size',2:'time'}},dynamo=False)
 print('exported',pathlib.Path(a.onnx).stat().st_size,flush=True)
if __name__=='__main__':main()
