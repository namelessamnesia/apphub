from parts import *
from scipy.sparse.csgraph import dijkstra
def sm(a,b,x):
 u=np.clip((x-a)/(b-a),0,1);return u*u*(3-2*u)
def dense(j,w):
 b=np.zeros((len(j),23))
 np.add.at(b,(np.arange(len(j))[:,None],j),w)
 return b
W=dense(j,w)
U=np.unique(v.round(5),axis=0)
edges=np.unique(np.sort(np.stack([e.ravel(),np.roll(e,1,axis=1).ravel()],axis=1),axis=1),axis=0)
q,r=edges.T;graph=coo_matrix((np.linalg.norm(U[q]-U[r],axis=1),(q,r)),shape=(len(U),)*2).tocsr()
for s,arm in [(1,12),(-1,20)]:
 x,y,z=v.T;x=x*s
 seed=(x>.167)&(y>1.075)&(y<1.154)
 D=dijkstra(graph,directed=False,indices=np.unique(I[seed]),min_only=True)[I]
 # Sleeves meet the body under the armpit. Weigh along the cloth surface.
 low=U[:,1]<1.165
 sub=graph.multiply(low[:,None]).multiply(low[None,:]).tocsr();sub.eliminate_zeros();L=connected_components(sub,directed=False)[1]
 label=L[np.argmax(s*U[:,0])]
 inner=(L!=label)&low&(U[:,0]*s>.05)
 torso=dijkstra(graph,directed=False,indices=np.flatnonzero(inner),min_only=True)[I]
 armD=dijkstra(graph,directed=False,indices=np.flatnonzero(L==label),min_only=True)[I]
 segment=sm(-.096,.135,np.nan_to_num(np.subtract(torso,armD,out=np.zeros_like(torso),where=np.isfinite(torso)|np.isfinite(armD))))
 mask=sm(.991,1.052,y)*sm(1.46,1.402,y)*sm(.067,.12,x)
 blend=sm(1.216,1.372,y)
 sleeve=segment*(1-blend)+sm(.152,.241,x)*blend
 collar=sm(.076,.164,x)*sm(1.195,1.36,y)
 f=sm(1.17,1.068,y-.28*(x-.239))
 V=np.zeros_like(W)
 V[:,arm]=sleeve*(1-f);V[:,arm+1]=sleeve*f
 V[:,arm-1]=(1-sleeve)*collar
 V[:,2]=(1-sleeve)*(1-collar)*sm(1.054,1.23,y)
 V[:,1]=1-V.sum(1)
 W=W*(1-mask[:,None])+V*mask[:,None]
 # Restore torso-only weights on skirt and side seams.
x,y,z=v.T
mask=sm(.675,.774,y)*sm(1.025,.96,y)*sm(.241,.207,abs(x))
side=sm(-.089,.089,x)
leg=sm(1.015,.885,y)*(.61+.39*sm(-.115,.065,z))+.39*sm(.85,.745,y)*(1-sm(-.115,.065,z))
V=np.zeros_like(W);V[:,0]=1-leg;V[:,7]=leg*side;V[:,15]=leg*(1-side)
W=W*(1-mask[:,None])+V*mask[:,None]
idx=np.argsort(-W,axis=1)[:,:4]
wt=np.take_along_axis(W,idx,axis=1)
wt=np.rint(wt/wt.sum(1,keepdims=True)*255).astype(int)
wt[:,0]+=255-wt.sum(1)
idx[wt==0]=0
assert wt.min()>=0 and (wt.sum(1)==255).all()
print('changed',np.sum((abs(dense(idx,wt/255)-dense(j,w))>.001).any(1)))
np.savez('skin.npz',idx=idx.astype('u1'),wt=wt.astype('u1'))
with open('./mesh','r+b') as f:
 f.seek(23*12+8+36*len(v));np.hstack([idx,wt]).astype('u1').tofile(f)
