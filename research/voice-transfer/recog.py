import vosk,numpy as np,soundfile as sf,json
from scipy.signal import resample_poly
vosk.SetLogLevel(-1)
v=vosk.Model("vosk-model-small-ru-0.22")
def rec(x):
 r=vosk.KaldiRecognizer(v,16000)
 r.AcceptWaveform((resample_poly(x,320,441)*28000).clip(-32767,32767).astype('<i2').tobytes())
 return json.loads(r.FinalResult())['text']
