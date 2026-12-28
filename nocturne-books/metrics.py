import numpy as np, soundfile as sf,parselmouth as pm,glob,json,os,onnxruntime as ort
from scipy.signal import resample_poly,find_peaks
from scipy.ndimage import gaussian_filter1d
R=22050
pack=json.load(open('assets/family.nvoice'))
def net(n):
 opt=ort.SessionOptions();opt.intra_op_num_threads=2
 return ort.InferenceSession('assets/silero/'+n+'.onnx',sess_options=opt,providers=['CPUExecutionProvider'])
enc=net('profile')
def spec(x):
 w=np.lib.stride_tricks.sliding_window_view(np.pad(x,(384,384),'reflect'),1024)[::256]
 return np.sqrt(abs(np.fft.rfft(w*np.hanning(1025)[:-1]))**2+1.e-6).T[None].astype('f')
def embed(x):return enc.run(None,{'spec':spec(x)})[0].ravel()
def cos(a,b):return np.dot(a,b)/np.linalg.norm(a)/np.linalg.norm(b)
def calc(x):
 x=x.astype(float); z=pm.Sound(x,R).to_pitch_ac(time_step=.01,pitch_floor=65,pitch_ceiling=295).selected_array['frequency']
 z=z[z>0]
 if len(z)<20:return None
 lo,med,hi=np.percentile(z,[10,50,90])
 rms=np.sqrt(np.mean(x[:len(x)//220*220].reshape(-1,220)**2,axis=1))
 a=20*np.log10(gaussian_filter1d(rms,1.6)+1e-7);a-=np.percentile(a,95)
 quiet=a<-31;edges=np.flatnonzero(np.diff(quiet.astype(int)))
 if len(edges) and quiet[edges[0]]:edges=edges[1:]
 sil=np.diff(edges)[::2];sil=sil[sil>=16]
 peaks=find_peaks(a,distance=11,prominence=5,height=-19)[0]
 frames=x[:len(x)//1024*1024].reshape(-1,1024)
 freq=np.fft.rfftfreq(1024,1/R)
 powr=np.mean(abs(np.fft.rfft(frames*np.hanning(1024)))**2,axis=0)
 return np.array([med,lo,hi,12*np.log2(hi/lo),len(peaks)*R/len(x),np.median(sil)*10 if len(sil) else np.nan,sil.sum()/len(a),10*np.log10(powr[(freq>=3000)&(freq<7500)].sum()/powr[(freq>100)&(freq<2500)].sum())])
