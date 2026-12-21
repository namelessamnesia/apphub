from v3 import *
m=np.fromfile("./check3","f").reshape(10,96,117,4,3)
from vtkmodules.vtkCommonCore import vtkPoints
from vtkmodules.vtkCommonDataModel import vtkPolyData,vtkCellArray
from vtkmodules.vtkCommonTransforms import vtkTransform
from vtkmodules.vtkFiltersModeling import vtkCollisionDetectionFilter
from vtkmodules.util.numpy_support import numpy_to_vtk,numpy_to_vtkIdTypeArray
def geom(X,t):
 p=vtkPolyData();pts=vtkPoints();pts.SetData(numpy_to_vtk(X,deep=True));p.SetPoints(pts)
 cells=vtkCellArray();cells.SetData(3,numpy_to_vtkIdTypeArray(t.astype('int64').flatten(),deep=True));p.SetPolys(cells);return p
def deform(p,j,w,f):
 return (np.einsum('nki,nkij->nkj',p[:,None]-bind[j],f[j,:3])*w[:,:,None]+f[j,3]*w[:,:,None]).sum(1)/255
sel=np.where((center[:,1]>.44)&(center[:,1]<.862)&(abs(center[:,0])<.22))[0]
ids,q=np.unique(tri[sel],return_inverse=True);q=q.reshape(-1,3)
def run(i):
 f=m[8,i]
 g=geom(deform(v[ids],idx[ids],wt[ids],f),q)
 cloth=geom(deform(P,J,W,f),np.array(faces[1]))
 col=vtkCollisionDetectionFilter()
 for k,obj in enumerate([g,cloth]):col.SetInputData(k,obj);col.SetTransform(k,vtkTransform())
 col.SetCollisionModeToAllContacts();col.SetNumberOfCellsPerNode(3);col.Update()
 n=col.GetNumberOfContacts()
 if n:
  js=np.unique([col.GetContactCells(0).GetValue(b) for b in range(n)])
  ys=center[sel[js],1];print(i,n,ys.min().round(3),ys.max().round(3),sum(ys<.645),flush=True)
for i in range(96):run(i)
print("96 frames complete")
