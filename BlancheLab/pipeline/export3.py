from v3 import *
vertices=v
import struct
par=parents
data=bytearray();views=a['bufferViews'];access=a['accessors']
def add(b):
 offset=len(data);data.extend(b);data.extend(b'\0'*(-len(data)%4));return offset
for i,d in enumerate(a['buffers']):
 off=add(open('assets/'+d['uri'],'rb').read())
 for v in views:
  if v['buffer']==i:v.update(buffer=0,byteOffset=v.get('byteOffset',0)+off)
for i,key in [(0,vertices),(3,idx),(4,wt)]:
 v=views[i];b=key.tobytes();o=v['byteOffset'];assert len(b)==v['byteLength'];data[o:o+len(b)]=b
def buffer(b):
 views.append(dict(buffer=0,byteOffset=add(b),byteLength=len(b)));return len(views)-1
for i in range(23,117):
 p=parents[i]
 a['nodes'][p+3].setdefault('children',[]).append(i+3)
 a['nodes'].append(dict(name=names[i-23],translation=(bind[i]-bind[p]).tolist()))
 a['skins'][0]['joints'].append(i+3)
ib=np.tile(np.eye(4,dtype='f'),(117,1,1));ib[:,3,:3]=-bind
access[12].update(count=117,bufferView=buffer(ib.tobytes()))
access[0].update(min=vertices.min(0).tolist(),max=vertices.max(0).tolist())
for d in a['images']:d.update(bufferView=buffer(open('assets/'+d.pop('uri'),'rb').read()),mimeType='image/jpeg')
def push(x,t):
 z=x.astype('<f');d=dict(bufferView=buffer(z.tobytes()),componentType=5126,count=len(z),type=t)
 if t=='SCALAR':d.update(min=[0],max=[float(z[-1])])
 access.append(d);return len(access)-1
def field(x,t,typ,normal=False):
 z=np.asarray(x,dtype={5121:'u1',5123:'u2',5126:'f'}[typ]);d=dict(bufferView=buffer(z.tobytes()),componentType=typ,count=len(z),type=t)
 if normal:d['normalized']=True
 if t=='VEC3':d.update(min=z.min(0).tolist(),max=z.max(0).tolist())
 access.append(d);return len(access)-1
def index(x):return field(np.asarray(x).flatten(),'SCALAR',5123)
parts=a['meshes'][0]['primitives'];parts[0]['indices']=index(tri[~liner])
def material(n,c):
 a['materials'].append(dict(name=n,doubleSided=True,pbrMetallicRoughness=dict(baseColorFactor=list((np.array(c)/255)**2.2)+[1.],metallicFactor=0.,roughnessFactor=.75)))
 return len(a['materials'])-1
parts.append(dict(attributes=parts[0]['attributes'],indices=index(tri[liner]),material=material('Shorts',[218,221,223])))
for g,(nm,col,start,stop) in enumerate([('Digits',[163,117,93],0,1560),('PleatedSkirt',[239,239,237],1560,len(P))]):
 sl=slice(start,stop)
 attrs=dict(POSITION=field(P[sl],'VEC3',5126),NORMAL=field(N[sl],'VEC3',5126),JOINTS_0=field(J[sl],'VEC4',5121),WEIGHTS_0=field(W[sl],'VEC4',5121,True))
 parts.append(dict(attributes=attrs,indices=index((np.array(faces[g])[:,::-1] if g else np.array(faces[g]))-start),material=material(nm,col)))
a['animations']=[]
credit='The data used in this project was obtained from mocap.cs.cmu.edu. The database was created with funding from NSF EIA-0196217.'
a['asset']['extras']={'credit':credit}
notes=['Бланш • проба движений','',credit,'BVH conversion by Bruce Hahne, via https://github.com/una-dinosauria/cmu-mocap','', 'GLB содержит отдельные клипы в исходном темпе. В обзорном ролике на каждый фрагмент отведено четыре секунды. Номера кадров BVH с нуля, 120 Гц.','У каждого пальца три сустава. Движения пальцев поставлены вручную. У юбки 64 точки управления, у хвоста две кости. Инерция, действие силы тяжести и ограничители рассчитаны заранее и записаны в клипы. Для произвольных новых движений потребуется пересчёт.','Проверять в Godot 4.8 можно через BlancheMotion.scn и AnimationPlayer. Сцена содержит модель и клипы без камеры и света. Отдельно приложен GLB.','']
for k,(name,num,start,end,title) in enumerate(clips):
 notes.append(f'{k+1:02}  {title} • {name} • CMU 14_{num:02}  {start}–{end}')
 sam=[];ch=[];tm=push(np.linspace(0,(end-start)/120,96),'SCALAR')
 def track(i,x,path):
  ch.append(dict(sampler=len(sam),target=dict(node=i+3,path=path)))
  sam.append(dict(input=tm,output=push(x,'VEC'+str(x.shape[1])),interpolation='LINEAR'))
 track(0,m[k,:,0,3],'translation')
 for i,p in enumerate(par):
  if i>=53:
   track(i,mul(m[k,:,0,:3],m[k,:,i,3]-m[k,:,0,3]),'translation')
   continue
  M=inv(m[k,:,i,:3]);M=m[k,:,p,:3]@M if i else M
  q=R.from_matrix(M).as_quat();q[1:]*=np.cumprod(np.where((q[1:]*q[:-1]).sum(1)<0,-1,1))[:,None];track(i,q,'rotation')
 a['animations'].append(dict(name=name,channels=ch,samplers=sam))
a['buffers']=[dict(byteLength=len(data))]
b=json.dumps(a).encode();b+=b' '*(-len(b)%4)
open('./qa/Blanche.glb','wb').write(struct.pack('<4sIII4s',b'glTF',2,28+len(b)+len(data),len(b),b'JSON')+b+struct.pack('<I4s',len(data),b'BIN\0')+data)
open('./qa/README.txt','w').write('\n'.join(notes))
json.dump([[n['name'] for n in a['nodes'][3:]],[c[0] for c in clips]],open('./qa/check.json','w'))
