import numpy as np,json
a=json.load(open('assets/blanche.gltf'))
def acc(i):
 d=a['accessors'][i];v=a['bufferViews'][d['bufferView']]
 return np.fromfile('assets/'+a['buffers'][v['buffer']]['uri'],dtype={5121:'u1',5123:'u2',5126:'f4'}[d['componentType']],offset=v.get('byteOffset',0),count=d['count']*dict(VEC3=3,VEC4=4,VEC2=2,SCALAR=1,MAT4=16)[d['type']]).reshape(d['count'],-1)
rest=-acc(12).reshape(-1,4,4)[:,3,:3]
if __name__=='__main__':
 for j in (10,9,14):
  x=acc(0)[(acc(3)==j).any(1)]-rest[j]
  print(j,rest[j],np.percentile(x,[0,5,50,95,100],axis=0))
  if j==14:
   for k in range(-16,4,2):
    y=x[(x[:,1]>=k/100)&(x[:,1]<(k+2)/100)]
    if len(y):print(k,y.mean(0),np.ptp(y,0))
