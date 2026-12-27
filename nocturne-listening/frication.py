"""Compare frames selected on source once, before and after Kotlin recovery."""
import sys
from pathlib import Path
import numpy as np
from scipy.io.wavfile import read

def samples(p):
    rate, x = read(p)
    assert rate == 22050 and x.ndim == 1
    return x.astype(float)

def power(x):
    return np.mean(x[:len(x)//220*220].reshape(-1,220)**2,axis=1)

print("probe,frames,lastFrameFromEnd,convertedDB,recoveredDB")
for p in sorted(Path(sys.argv[1]).glob("*-base.wav")):
    x = samples(p)
    key = p.stem.removesuffix("-base")
    y = samples(p.with_name(key+("-7.wav" if "-0-" in key else "-8.wav")))
    z = samples(Path(sys.argv[2])/(key+"-recovered.wav"))
    assert len(x)==len(y)==len(z)
    mask = (power(x)>.0025*np.mean(x*x)) & (power(np.diff(x,prepend=x[0]))>.352*power(x))
    def relative(a):
        return power(a)[mask]/np.mean(a*a)
    def delta(a):
        return round(10*np.log10(np.median(relative(a)/relative(x))),2)
    print(key,mask.sum(),len(mask)-np.where(mask)[0][-1],delta(y),delta(z),sep=",")
