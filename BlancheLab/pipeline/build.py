from mesh import *
from PIL import Image
with open('./mesh','wb') as out:
 rest.tofile(out)
 for i,name in [(0,'body'),(6,'face')]:
  tex=np.array(Image.open('assets/blanche_'+name+'.jpg').convert('RGB'))
  uv=acc(i+2);rgb=tex[((uv[:,1]%1)*(len(tex)-1)).astype(int),((uv[:,0]%1)*(tex.shape[1]-1)).astype(int)]
  np.array([len(uv),acc(i+5).size],dtype='i').tofile(out)
  np.hstack([acc(i),acc(i+1),rgb]).astype('f').tofile(out)
  np.hstack([acc(i+3),acc(i+4)]).astype('u1').tofile(out)
  acc(i+5).astype('i').tofile(out)
