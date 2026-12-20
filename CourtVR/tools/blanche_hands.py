"""Bake rest-space digit regions on Blanche. Only unused hand channels are changed."""
from pathlib import Path
from struct import iter_unpack
root = Path(__file__).resolve().parents[1] / 'assets'
path = root / 'blanche_flex.bin'
data = bytearray(path.read_bytes())
counts = [0]*10
for i, (x,y,z) in enumerate(iter_unpack('<fff',(root/'blanche_00.bin').read_bytes())):
    if abs(x)<.26 or y>.902:
        continue
    # The thumb runs along the inner palm, in front of the index.
    thumb = abs(x)<.315 and z>.008 and y>.801
    digit = 0 if thumb else 1 if z>.013 else 2 if z>-.002 else 3 if z>-.017 else 4
    depth = min(1.,max(0.,(.902-y)/.084 if thumb else (.864-y)/.088))
    if depth>0:
        counts[digit+(5 if x<0 else 0)]+=1
        data[i*4:i*4+4]=bytes((round(digit*51),round(depth*255),255,255))
assert min(counts)>0
print(counts)
path.write_bytes(data)
