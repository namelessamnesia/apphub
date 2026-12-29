"""Held-out speech score, not a substitute for blind human listening."""
import argparse,pathlib,sys,math,json,numpy as np,parselmouth as pm
from scipy.signal import resample_poly
from prepare_dataset import metrics, wave, norm, unit
from verify import enc
p=argparse.ArgumentParser();p.add_argument('folders',nargs='+');p.add_argument('--report',default='lite/holdout-results.json');a=p.parse_args()
def edit(x,y):
 row=list(range(len(y)+1))
 for i,xx in enumerate(x,1):
  nxt=[i]
  for j,yy in enumerate(y,1):nxt.append(min(row[j]+1,nxt[-1]+1,row[j-1]+(xx!=yy)))
  row=nxt
 return row[-1]
prompts={k:v for k,v in (r.rstrip().split('\t',1) for r in open('lite/teacher/prompts.tsv')) if k.startswith('h')}
def features(f):
 sr,x=wave(f);s=pm.Sound(x,sr);f0=s.to_pitch(.01,55,350).selected_array['frequency'];voiced=f0[f0>0]
 g=math.gcd(sr,16000);v=unit(enc(resample_poly(x,16000//g,sr//g)))
 frame=max(1,sr//50);frames=x[:len(x)//frame*frame].reshape(-1,frame)
 rms=np.sqrt((frames*frames).mean(1));active=np.where(rms>max(.003,rms.max()*.025))[0]
 tail=(len(frames)-1-active[-1])*.02 if len(active) else len(x)/sr
 return v, np.percentile(voiced,[10,50,90]).tolist() if len(voiced) else [0,0,0],float(tail)
report={}
for folder in a.folders:
 rows={}
 for k,t in prompts.items():
  f=pathlib.Path(folder)/(k+'.wav')
  if not f.exists():continue
  m=metrics(f,t);v,pitch,tail=features(f);m['edits']=edit(norm(t),norm(m['heard']));m['words']=len(norm(t));m['pitch']=pitch;m['tail']=tail
  tf=pathlib.Path('lite/teacher/holdout')/(k+'.wav')
  if tf.exists():m['teacher_similarity']=float(v@features(tf)[0])
  rows[k]=m
  print(folder,k,'exact',m['exact'],'edits',m['edits'],'target',round(m['score'],3),'nearest',m['nearest'],'pitch',np.round(pitch).astype(int),'tail',round(tail,2),'teacher',round(m.get('teacher_similarity',0),3),flush=True)
 values=list(rows.values())
 if values:
  agg=dict(n=len(values),exact=sum(m['exact'] for m in values),wer=sum(m['edits'] for m in values)/sum(m['words'] for m in values),
   target_median=float(np.median([m['score'] for m in values])),nearest=sum(m['nearest']==5 for m in values),teacher_median=float(np.median([m['teacher_similarity'] for m in values if 'teacher_similarity' in m])) if any('teacher_similarity' in m for m in values) else None,tail_max=max(m['tail'] for m in values))
  report[folder]={'aggregate':agg,'rows':rows};print('AGG',folder,agg,flush=True)
pathlib.Path(a.report).write_text(json.dumps(report,ensure_ascii=False,indent=2))
