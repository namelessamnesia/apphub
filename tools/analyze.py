"""Local FLAC feature extraction. Run with python tools/analyze.py <audio-dir> <working-dir>."""
import sys,pathlib,re,subprocess as sp, numpy as np
from scipy import signal,fft
folder,target=map(pathlib.Path,sys.argv[1:])
target.mkdir(exist_ok=True)
for f in sorted(folder.glob('*.flac')):
 title=re.split(r' [-–] ',f.stem)[-1]
 print(title,flush=True)
 out=target/title
 if out.with_suffix('.npz').exists():continue
 def audio(args):
  return sp.run(['ffmpeg','-nostdin','-hide_banner','-i',str(f),'-map','0:a:0',*args,'-'],stdout=sp.PIPE,stderr=sp.PIPE,check=True)
 log=audio(['-af','ebur128=peak=sample','-f','null']).stderr.decode(errors='ignore').split('Summary:')[-1]
 out.with_suffix('.log').write_text(log)
 x=np.frombuffer(audio(['-ar','22050','-f','f32le']).stdout,np.float32).reshape(-1,2)
 mono=x.mean(axis=1)
 duration=len(mono)/22050
 rms=[];corr=[];spec=[];low=[]
 for i in range(0,len(x)-11025,11025):
  v=x[i:i+11025];y=mono[i:i+11025]
  rms.append(np.sqrt(np.mean(v*v)))
  corr.append(np.mean(v[:,0]*v[:,1])/(np.sqrt(np.mean(v[:,0]**2)*np.mean(v[:,1]**2))+1e-12))
  a=abs(fft.rfft(y*np.hanning(len(y))))/len(y)
  low.append(a[:510])
  spec.append([np.sqrt(np.sum(a[j:k]**2)) for j,k in zip([10,30,60,125,250,500,1000,2000,4000],[30,60,125,250,500,1000,2000,4000,5500])])
 # 5 ms hop. Spectral flux by band, half-wave rectified.
 sig=signal.resample_poly(mono,2,1)
 frames=np.lib.stride_tricks.sliding_window_view(sig,2048)[::220]
 flux=[]
 for i in range(0,len(frames),1024):
  a=abs(fft.rfft(frames[max(0,i-2):i+1024]*np.hanning(2048).astype('f'),axis=1))
  d=np.maximum(0,np.diff(np.log1p(a*.4),axis=0))
  flux.append(np.stack([d[-min(len(d),min(1024,len(frames)-i)):,j:k].mean(axis=1) for j,k in [(1,7),(7,50),(50,420)]],axis=1))
 flux=np.vstack(flux)
 np.savez(out,duration=duration,flux=flux,spec=spec,corr=corr,rms=rms,low=low)
