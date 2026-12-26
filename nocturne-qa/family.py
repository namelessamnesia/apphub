"""Generate test profiles from the fixed synthetic samples, never from private inputs."""
import sys,json,wave,numpy as np,torch
from pathlib import Path
from torch.jit.mobile import _load_for_lite_interpreter
d=Path(sys.argv[1])
model=_load_for_lite_interpreter(str(d/'profile.ptl'))
def embedding(name):
    with wave.open(str(d/(name+'.wav'))) as f:
        x=np.frombuffer(f.readframes(f.getnframes()),dtype='<i2')/32768.
    x=np.interp(np.arange(len(x)*22050//24000)*24000/22050,np.arange(len(x)),x)
    s=np.lib.stride_tricks.sliding_window_view(np.pad(x,384,'reflect'),1024)[::256]
    mag=np.sqrt(abs(np.fft.rfft(s*np.hanning(1025)[:-1]))**2+1e-6)
    inp=torch.from_numpy(np.ascontiguousarray(mag.T[None],np.float32))
    return model(inp).reshape(256).tolist()

test=[embedding('aidar'),embedding('eugene')]
# Deliberately swap the sources. Both synthetic timbres pass through the neural converter.
out=dict(format='nocturne.openvoice.v2.1',names=['Диктор А','Диктор Б','Диктор В'],vectors=test[::-1]+[embedding('kseniya')],bases=test,defaults=[0,1,0])
(d.parent/'family.nvoice').write_text(json.dumps(out),encoding='utf-8')
for f in d.glob('*.wav'): f.unlink()
