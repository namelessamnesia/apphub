"""Measures entire files and active spans. The latter still contain internal pauses."""
from pathlib import Path
import sys, csv
import numpy as np
from scipy.io.wavfile import read
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from measure import metrics

out=csv.writer(sys.stdout,lineterminator="\n")
out.writerow("file seconds p10Hz p50Hz p90Hz last10Hz tail180dB tail4kHzdB p05dB leadSec trailSec insidePauseSec".split())
for arg in sorted(sys.argv[1:]):
    p=Path(arg)
    fs,x=read(p)
    frame=fs//100
    power=np.mean(x[:len(x)//frame*frame].astype(float).reshape(-1,frame)**2,axis=1)
    active=np.flatnonzero(power>power.max()*.001)
    gaps=np.diff(active)-1
    times=[active[0],len(power)-1-active[-1],gaps[gaps>=15].sum()]
    out.writerow([p.name]+[round(float(v),3) for v in metrics(p)+[t*frame/fs for t in times]])
