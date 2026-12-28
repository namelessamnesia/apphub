"""Compare the same Android instrumentation cases between two artifact ZIP extractions."""
import sys, csv, hashlib
from pathlib import Path
from scipy.io.wavfile import read
import numpy as np
before,after=map(Path,sys.argv[1:])
out=csv.writer(sys.stdout,lineterminator="\n")
out.writerow("name same oldSamples newSamples oldSHA256 newSHA256".split())
files=sorted(before.glob('stock-ab-*.wav'))
assert len(files)==18
for p in files:
    q=after/p.name
    a,b=[hashlib.sha256(t.read_bytes()).hexdigest() for t in (p,q)]
    rate,x=read(p)
    sr,y=read(q)
    assert rate==sr==22050 and np.abs(y.astype(float)).max()>1000
    out.writerow([p.name,int(a==b),len(x),len(y),a,b])
