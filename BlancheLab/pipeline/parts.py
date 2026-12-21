from mesh import *
from scipy.sparse import coo_matrix
from scipy.sparse.csgraph import connected_components
v=acc(0);j=acc(3);w=acc(4)/255;tri=acc(5).reshape(-1,3)
_,I=np.unique(v.round(5),axis=0,return_inverse=True);I=I.flatten()
e=I[tri];l=connected_components(coo_matrix((np.ones(e.size),(e.ravel(),np.roll(e,1,axis=1).ravel())),shape=(I.max()+1,)*2),directed=False)[1][I]
if __name__=='__main__':
 for k in np.bincount(l).argsort()[::-1][:22]:
  sel=l==k
  print(k,sel.sum(),v[sel].min(0).round(3),v[sel].max(0).round(3),np.bincount(j[sel,0]).argsort()[::-1][:4])
