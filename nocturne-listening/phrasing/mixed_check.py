"""Run with local Whisper-small, candidate and merged Android artifact directories."""
import hashlib
from pathlib import Path
import sys,wave,subprocess
import numpy as np
from faster_whisper import WhisperModel

asr=WhisperModel(sys.argv[1],device="cpu",compute_type="int8",cpu_threads=2)
signals=[]
for root in sys.argv[2:]:
    path=Path(root)/'stock-context-1.wav'
    with wave.open(str(path)) as f:
        assert f.getframerate()==24000 and f.getnchannels()==1 and f.getsampwidth()==2
        x=np.frombuffer(f.readframes(f.getnframes()),'<i2')
    signals.append(x)
    print(root,hashlib.sha256(path.read_bytes()).hexdigest(),len(x))
    active=np.flatnonzero(np.abs(x.astype(float))>32768*10**(-37/20))
    cuts=np.flatnonzero(np.diff(active)>2160)
    print('Speech spans at -37 dBFS with gaps >90 ms',
          [(round(int(a[0])/24000,4),round(int(a[-1])/24000,4)) for a in np.split(active,cuts+1)])
    for label,start,end,language in [('whole',0,None,'en'),('before',0,1,'ru'),
             ('middle',1,2.10,'en'),('after',2.10,None,'ru')]:
        # Same resampler as the initial whole-file measurement.
        raw=subprocess.check_output(['ffmpeg','-v','error','-i',str(path),'-ar','16000','-ac','1','-f','f32le','-'])
        audio=np.frombuffer(raw,'<f4')[int(start*16000):int(end*16000) if end else None].copy()
        segments,_=asr.transcribe(audio,language=language,beam_size=3,condition_on_previous_text=False)
        print(label,[(round(s.start,2),round(s.end,2),s.text.strip()) for s in segments],flush=True)
a,b=signals
for name,x,y in [('prefix',a,b),('suffix',a[::-1],b[::-1])]:
    n=min(len(x),len(y))
    print(name,'exact matching samples',np.flatnonzero(x[:n]!=y[:n])[0])
