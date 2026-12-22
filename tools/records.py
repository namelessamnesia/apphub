"""Generate compact educational data, no encoded audio or excerpts."""
import numpy as np,json,re,sys
from pathlib import Path
from scipy.signal import find_peaks
from scipy.ndimage import gaussian_filter1d
directory=Path(sys.argv[1])
bpms={'Viol':109,'Aufstand':126,'Hatred':126,'The Lack Of Hope':116,'Pursuit':109,'Nameless':142,'Piece Of Future':88,'Hate Or Glory':103}
def norm(v):
 return np.clip(np.round(v/np.maximum(1e-8,np.percentile(v,98,axis=0))*100),0,100).astype(int).tolist()
def note(f):
 m=round(69+12*np.log2(f/440))
 return 'C C♯ D E♭ E F F♯ G A♭ A B♭ B'.split()[m%12]+str(m//12-1)
def peaks(a):
 ix=find_peaks(a,distance=4)[0]
 out=[]
 for k in sorted([k for k in ix if 17<=k<=220],key=lambda k:-a[k])[:3]:
  x,y,z=np.log(a[k-1:k+2]+1e-10)
  freq=round(float(2*k+(x-z)/(x-2*y+z+1e-12)),1)
  out.append([freq,note(freq)])
 return out
results=[]
for title,bpm in bpms.items():
 z=np.load(directory/(title+'.npz'));t=float(z['duration']);r=z['rms'];s=z['spec'];a=z['flux']
 log=(directory/(title+'.log')).read_text()
 level,lra,pk=[float(re.search(key+r':\s+([-0-9.]+)',log)[1]) for key in ['I','LRA','Peak']]
 # Verify candidates by periodic onset energy across the recording.
 rate=44100/220;time=(np.arange(len(a))+1)*220/44100+1024/44100
 v=(a/(a.mean(axis=0)+1e-10)).mean(axis=1)
 power=abs(np.fft.rfft(v-v.mean(),1048576))
 freq=np.arange(len(power))*rate*60/1048576
 pp=find_peaks(power,distance=120)[0];pp=pp[(freq[pp]>60)&(freq[pp]<340)]
 puls=[round(float(freq[i]),2) for i in sorted(pp,key=lambda k:-power[k])[:6]]
 # strongest changes of mean logarithmic band levels, 4s before and after
 db=20*np.log10(s+1e-6);lr=np.clip(db-db.max(axis=0),-44,0)
 def diff(i):return db[i:i+8].mean(axis=0)-db[i-8:i].mean(axis=0)
 ix=np.arange(20,len(r)-20)
 score=[np.linalg.norm(np.clip(diff(i),-24,24)) for i in ix]
 picks=[]
 for i in ix[np.argsort(score)[::-1]]:
  if all(abs(j-i)>24 for j in picks):picks.append(int(i))
  if len(picks)==9:break
 changes=[]
 for i in sorted(picks):
  delta=diff(i);j=int(np.argmax(abs(delta)))
  changes.append([i/2,j,round(float(delta[j]),1),peaks(z['low'][i:i+8].mean(axis=0))])
 # find 4 adjacent cycles with strong repeated LF onsets, independent of downbeat.
 step=15/bpm;len4=64*step
 candidates=[]
 for start in np.arange(8,t-len4-6,4):
  sub=(time>=start)&(time<start+len4)
  sc=abs(np.sum(a[sub,0]*np.exp(-2j*np.pi*time[sub]/(4*step))))
  candidates.append((sc,start))
 start=max(candidates)[1]
 sx=(time>=start)&(time<start+len4)
 x=gaussian_filter1d(a,2,axis=0)
 offsets=np.arange(0,step*4,.004)
 def grid(off):return np.minimum(len(a)-1,np.searchsorted(time,start+off+step*np.arange(64)))
 off=max(offsets,key=lambda d:np.sum(x[grid(d)[::4],0]))
 gridtime=start+off
 strength=np.stack([np.max(x[k-4:k+5],axis=0) for k in grid(off)]).reshape(4,16,3).mean(axis=0)
 bands=np.clip(np.rint(100+lr/44*100),0,100).astype(int)
 # Resonant features away from the first 80ms of each pulse.
 seq=[]
 for k in range(8):
  i=round((gridtime+4*k*step)*2)
  seq.append([i/2,peaks(z['low'][i])])
 n=int(len(s)//3)
 results.append(dict(title=title,bpm=bpm,periods=puls,duration=round(t,3),lufs=level,lra=lra,peak=pk,changes=changes,grid=norm(strength),start=round(gridtime,3),tones=seq,history=np.concatenate([bands,np.array(norm(r))[:,None],np.round(100*z['corr'])[:,None].astype(int)],axis=1).tolist()))
 print(title,puls[:3],round(gridtime,2),[(int(c[0]),c[1],int(c[2])) for c in changes])
 print(' '.join(str(c[1][0]) for c in seq if c[1]))
Path(sys.argv[2]).write_text('window.MichelRecords='+json.dumps(results,ensure_ascii=False,separators=(',',':'))+';\n')
