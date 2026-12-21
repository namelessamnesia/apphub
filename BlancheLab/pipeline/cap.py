from mesh import *
from scipy.spatial.transform import Rotation as R
from scipy.ndimage import gaussian_filter1d as gf
import glob
def fk(path):
 header,raw=open(path).read().split("MOTION")
 names=[];par=[];offset=[];stack=[];end=False
 for line in header.splitlines():
  t=line.split()
  if not t: continue
  if t[0] in ('ROOT','JOINT'):
   par.append(stack[-1] if stack else -1);names.append(t[1]);end=False
  if t[0]=='End':end=True
  if t[0]=='{':stack.append(len(names)-1)
  if t[0]=='}':stack.pop()
  if t[0]=='OFFSET' and not end:offset.append(np.array(t[1:],float))
 vals=raw.strip().splitlines(); f=int(vals[0].split()[-1]);x=np.loadtxt(vals[2:]);assert x.shape==(f,3*len(names)+3)
 m=R.from_euler("ZYX",x[:,3:].reshape(-1,3),degrees=True).as_matrix().reshape(f,-1,3,3)
 p=np.zeros((f,len(names),3));p[:,0]=x[:,:3]
 for j,pa in enumerate(par):
  if pa<0:continue
  p[:,j]=p[:,pa]+m[:,pa]@offset[j];m[:,j]=m[:,pa]@m[:,j]
 return names,p,m
if __name__=='__main__':
 for path in glob.glob('14*.bvh'):
  names,p,m=fk(path);print(path,len(p),p[100,0],p[100,names.index('LeftArm')]-p[100,names.index('RightArm')])
  np.savez(path[:-4],names=names,p=p,m=m)
 print(names)
