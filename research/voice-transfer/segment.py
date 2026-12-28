from metrics import *
import sherpa_onnx as sh
from scipy.cluster.hierarchy import linkage,fcluster
from scipy.signal import butter,sosfilt
e=sh.SpeakerEmbeddingExtractor(sh.SpeakerEmbeddingExtractorConfig(model='speaker.onnx',num_threads=2))
def voice(x):
 s=e.create_stream();s.accept_waveform(16000,x);s.input_finished()
 v=np.array(e.compute(s));return v/np.linalg.norm(v)
def read(f,start):
 f.seek(int(start*f.samplerate));st=f.read(f.samplerate*6,dtype='float32',always_2d=True)
 x=st.mean(1);side=st[:,0]-st[:,-1]
 z=resample_poly(x,R,f.samplerate)
 return sosfilt(butter(3,72,fs=R,btype='highpass',output='sos'),z).astype('f'),np.std(side)/(np.std(x)+1e-7)
