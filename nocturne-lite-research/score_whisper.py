"""Independent ASR on original neutral hold-outs; no source transcripts or expected-text prompt."""
import argparse,json,pathlib,re,time
from faster_whisper import WhisperModel
p=argparse.ArgumentParser();p.add_argument('folders',nargs='+');p.add_argument('--out',default='lite/whisper-results.json');a=p.parse_args()
def norm(t):return re.findall('[а-я]+',t.lower().replace('ё','е'))
def edit(x,y):
 row=list(range(len(y)+1))
 for i,xx in enumerate(x,1):
  nxt=[i]
  for j,yy in enumerate(y,1):nxt.append(min(row[j]+1,nxt[-1]+1,row[j-1]+(xx!=yy)))
  row=nxt
 return row[-1]
prompts={k:v for k,v in (r.rstrip().split('\t',1) for r in open('lite/teacher/prompts.tsv')) if k.startswith('h')}
m=WhisperModel('lite/asr-small',device='cpu',compute_type='int8',cpu_threads=3,num_workers=1,local_files_only=True)
out={}
for folder in a.folders:
 rows={}
 for k,t in prompts.items():
  f=pathlib.Path(folder)/(k+'.wav')
  if not f.exists():continue
  started=time.monotonic();segments,_=m.transcribe(str(f),language='ru',beam_size=5,temperature=0.,condition_on_previous_text=False,vad_filter=False)
  heard=' '.join(s.text for s in segments);errors=edit(norm(t),norm(heard));rows[k]={'heard':heard,'edits':errors,'words':len(norm(t))}
  print(folder,k,'edits',errors,'seconds',round(time.monotonic()-started,2),flush=True)
 if rows:
  ag={'n':len(rows),'exact':sum(r['edits']==0 for r in rows.values()),'wer':sum(r['edits'] for r in rows.values())/sum(r['words'] for r in rows.values())}
  out[folder]={'aggregate':ag,'rows':rows};print('AGG',folder,ag,flush=True)
  pathlib.Path(a.out).write_text(json.dumps(out,ensure_ascii=False,indent=2))
