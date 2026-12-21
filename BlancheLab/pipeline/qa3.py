import numpy as np
m,n=[np.fromfile('./'+s,'f').reshape(10,96,117,4,3) for s in ('m3','check3')]
e=np.linalg.norm((m-n)[:,:,:,3],axis=-1)*1000
print(np.percentile(e,[50,95,99,100]),e.max((1,2)))
print('ankle drift',np.ptp(n[:,:,[9,17],3],axis=1).max()*1000)
a=np.degrees(np.arccos(np.clip(((m[:,:-1,:,:3]*m[:,1:,:,:3]).sum((-1,-2))-1)/2,-1,1)))
print(a.max((1,2)),a.max(1).argmax(1))
assert np.isfinite(n).all()
assert e.max()<1.5, "Position error over 1.5 mm"
assert np.ptp(n[:,:,[9,17],3],axis=1).max()*1000 < .1, "Foot drift over 0.1 mm"
