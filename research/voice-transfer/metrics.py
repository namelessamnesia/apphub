import numpy as np, soundfile as sf,parselmouth as pm,glob,json,os
from scipy.signal import resample_poly,find_peaks
from scipy.ndimage import gaussian_filter1d
R=22050

def net(n):
 import onnxruntime as ort
 ort.disable_telemetry_events()
 opt=ort.SessionOptions();opt.intra_op_num_threads=2
 return ort.InferenceSession('assets/silero/'+n+'.onnx',sess_options=opt,providers=['CPUExecutionProvider'])

def spec(x):
 w=np.lib.stride_tricks.sliding_window_view(np.pad(x,(384,384),'reflect'),1024)[::256]
 return np.sqrt(abs(np.fft.rfft(w*np.hanning(1025)[:-1]))**2+1.e-6).T[None].astype('f')

def cos(a,b):return np.dot(a,b)/np.linalg.norm(a)/np.linalg.norm(b)
