"""Bake Blanche's leg contours once, using original rest-space positions and normals.
Run on the original asset pair from 7aca7fa. Refuse to apply twice.
"""
from pathlib import Path
from hashlib import sha256
import numpy as np

assets = Path(__file__).resolve().parents[1] / "assets"
paths = [assets / f"blanche_0{i}.bin" for i in range(2)]
def sculpt(points):
    x,y,z = points.T
    side = np.sign(x)
    # Follow the centerline as the shin widens into the knee.
    h = np.array([.22,.30,.36,.42,.46,.50,.54,.59,.68,.75])
    dx = abs(x) - np.interp(y,h,[.123,.120,.117,.116,.110,.100,.095,.090,.089,.09])
    dz = z - np.interp(y,h,[-.033,-.032,-.032,-.030,-.024,-.013,-.006,.003,.008,.008])
    r = np.maximum(.025,np.hypot(dx,dz))
    lateral,front = dx/r,dz/r
    def bulge(height,length,axis,center,width):
        return np.exp(-((y-height)/length)**2-((axis-center)/width)**2)
    def ease(t):
        t = np.clip(t,0,1)
        return t*t*(3-2*t)
    rear = ease((.18-front)/.75)
    # Medial belly descends lower. Taper into the Achilles above the sock.
    mm = rear*(5.1*bulge(.345,.066,lateral,-.46,.39)
               +4.1*bulge(.383,.055,lateral,.51,.39)
               -2.6*bulge(.264,.043,lateral,0.,1.3))
    mm += 1.9*bulge(.358,.077,front,-.16,.47)
    mm -= 2.1*bulge(.263,.043,front,-.10,.79)
    # Shin ridge, patella, patellar tendon and the inside of the lower quadriceps.
    mm += ease(front/.65)*(1.6*bulge(.37,.099,lateral,-.12,.22)
           +4.6*bulge(.516,.029,lateral,0.,.53)
           -1.5*bulge(.476,.016,lateral,.05,.63)
           +3.8*bulge(.594,.054,lateral,-.59,.42))
    mm -= 2.3*bulge(.544,.029,front,-.22,.65)
    mm *= ease((y-.235)/.036)*ease((.722-y)/.067)
    return points + .001*mm[:,None]*np.stack([side*lateral,np.zeros_like(y),front],axis=1)

def bake():
    p,n = [np.fromfile(path,'<f4').reshape(-1,3).astype(float) for path in paths]
    assert p.shape == n.shape == (46753,3)
    # Refuse to accumulate an offset on an already shaped mesh.
    original = np.fromfile(assets/'blanche_03.bin','<u2',count=171870).reshape(-1,3)
    q = sculpt(p)
    if [sha256(path.read_bytes()).hexdigest() for path in paths] != [
        "d7f876cc9e628a6478b85f1e9c3749543c8ae70704e89fecce9088c4d3138408",
        "3dd7e33247492b720574a3fd66d394ebf11a4510e7a4666cb0c3ad15dcc2b35d",
    ]:
        raise SystemExit("Unexpected or previously baked mesh. Restore the original pair first.")
    eps = .00001
    # Inverse transpose of the deformation gradient preserves the artist's smooth normals.
    J = np.stack([(sculpt(p+d)-sculpt(p-d))/(2*eps) for d in np.eye(3)*eps],axis=2)
    assert np.linalg.det(J).min()>.62
    normals = np.linalg.solve(J.transpose(0,2,1),n[:,:,None])[:,:,0]
    normals /= np.maximum(1e-8,np.linalg.norm(normals,axis=1,keepdims=True))
    moved = np.linalg.norm(q-p,axis=1)
    normals[moved==0]=n[moved==0]
    def faces(v):
        a,b,c=v[original].transpose(1,0,2)
        return np.cross(b-a,c-a)
    before,after=faces(p),faces(q)
    assert (before*after).sum(axis=1).min()>=-1e-16
    assert .004 < moved.max() < .007
    for path,data in zip(paths,[q,normals]):
        data.astype('<f4').tofile(path)
    print('Vertices',np.count_nonzero(moved),'peak mm',round(1000*moved.max(),2),'faces',len(original))

if __name__=='__main__': bake()
