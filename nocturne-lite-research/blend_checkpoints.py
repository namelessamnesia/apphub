"""Experimental conservative adaptation: keep original text/prosody parameters or interpolate."""
import argparse,torch,pathlib
p=argparse.ArgumentParser();p.add_argument('base');p.add_argument('student');p.add_argument('out');p.add_argument('--mode',choices=['restore-text','blend'],required=True);p.add_argument('--alpha',type=float,default=.6);a=p.parse_args()
b=torch.load(a.base,weights_only=True,map_location='cpu')['state_dict'];s=torch.load(a.student,weights_only=True,map_location='cpu')
n=0
for k,v in s['state_dict'].items():
 if not k.startswith('model_g.') or k not in b or b[k].shape!=v.shape or not torch.is_floating_point(v):continue
 if a.mode=='restore-text' and (k.startswith('model_g.enc_p.') or k.startswith('model_g.dp.')):s['state_dict'][k]=b[k];n+=1
 elif a.mode=='blend':s['state_dict'][k]=b[k].lerp(v,a.alpha);n+=1
pathlib.Path(a.out).parent.mkdir(exist_ok=True);torch.save(s,a.out)
print('changed',n)
