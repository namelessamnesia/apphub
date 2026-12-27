"""Run with the extracted Russian lab directory as argv[1]."""
from pathlib import Path
import sys
import numpy as np
import parselmouth as pm
from scipy.signal import welch

def metrics(path):
    s = pm.Sound(str(path))
    x = s.values[0]
    fs = int(s.sampling_frequency)
    pitch = s.to_pitch(.01, 70, pitch_ceiling=400).selected_array['frequency']
    voiced = pitch[pitch > 0]
    db = lambda power: 10*np.log10(max(power, 1e-12))
    ref = np.mean(x*x)
    tail = x[-int(.18*fs):]
    f, p = welch(tail, fs, nperseg=512, scaling='density')
    frames = x[:len(x)//(fs//50)*(fs//50)].reshape(-1, fs//50)
    return [s.duration, *np.percentile(voiced,[10,50,90]), np.median(voiced[-10:]),
            db(np.mean(tail**2)/ref), db(p[f>4000].sum()*(f[1]-f[0])/ref),
            db(np.percentile(np.mean(frames**2,axis=1),5)/ref)]

if __name__ == '__main__':
    print('file,s,f10,f50,f90,last10voicedHz,tail180dB,tail180above4kdB,p05frameDB')
    for path in sorted(Path(sys.argv[1]).glob('*.wav')):
        print(path.stem, *('%.3f'%v for v in metrics(path)), sep=',')
