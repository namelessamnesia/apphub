from refine import *
from scipy.spatial.transform import Rotation
from scipy.ndimage import gaussian_filter1d
B=list(bind[:23]);parents=parents[:23];names=[]
R0=inv(m[:,:,:23,:3]).astype(float)
Y=m[:,:,:23,3].astype(float)
rots=list(R0.transpose(2,0,1,3,4));pos=list(Y.transpose(2,0,1,3))
def mm(M,x):return np.einsum('...ij,...j->...i',M,x)
def axis(ax,angles):return R.from_euler(ax,np.asarray(angles).reshape(-1,1)).as_matrix().reshape(10,96,3,3)
def bone(name,p,t,A,newpos=None):
 d=np.array(t)-B[p];names.append(name);parents.append(p);B.append(t);rots.append(A);pos.append(pos[p]+mm(rots[p],d) if newpos is None else newpos);return len(B)-1
def spring(target,omega,damping=.8,force=0):
 out=target.copy()
 for k,(_,_,l,r,_) in enumerate(clips):
  dt=(r-l)/120/95/4;vel=0.;q=target[k,0].copy()
  for i in range(96):
   for step in range(4):
    vel=vel+dt*(omega**2*(target[k,i]-q)-2*omega*damping*vel+(force[k,i] if isinstance(force,np.ndarray) else force))
    q=q+dt*vel
   out[k,i]=q
 return out
def rv(M):return R.from_matrix(M.reshape(-1,3,3)).as_rotvec().reshape(10,96,3)
def rm(x):return R.from_rotvec(x.reshape(-1,3)).as_matrix().reshape(10,96,3,3)
# angular spring with gravity torque and back constraint
for b,omega,frac in [(5,24,.76),(6,16,.52)]:
 base=rots[4] if b==5 else rots[5]
 anchor=pos[b]
 accel=np.array([np.gradient(np.gradient(gf(q,3,axis=0),axis=0),axis=0)*(95*120/(c[3]-c[2]))**2 for q,c in zip(anchor,clips)])
 down=mm(base,norm(off[6]))
 torque=np.cross(down,np.array([0,-9.81,0])-np.clip(accel,-5,5))
 target=rv(base)+torque*(1-frac)/9.81
 angles=spring(target,omega,.78)
 # keep the tail outside the back when the head pitches forward
 angles[:,:,0]=np.maximum(angles[:,:,0],rv(rots[2])[:,:,0]-.045)
 angles[:,:,0]=np.minimum(angles[:,:,0],rv(rots[4])[:,:,0]+.38)
 angles[:,:,0]=np.maximum(angles[:,:,0],rv(rots[4])[:,:,0]-(.23 if b==5 else .65))
 rots[b]=rm(angles)
 if b==5:pos[6]=pos[5]+mm(rots[5],off[6])
extra=[];faces=[[],[],[]]
def add(p,n,j,w,color):
 extra.append((p,n,j+[0]*(4-len(j)),w+[0]*(4-len(w)),color));return len(extra)-1
def connect(start,N,rows,group):
 for r in range(rows-1):
  for i in range(N):
   a=start+r*N+i;b=start+r*N+(i+1)%N
   faces[group].extend([[a,b,a+N],[a+N,b,b+N]])
verts=acc(0);idx=idx.copy();wt=wt.copy()
idx[idx>=26]=22;idx[idx>=23]=14
for h,s in [(14,1),(22,-1)]:
 dx,dy,dz=(verts-rest[h]).T;dx=dx*s
 hand=(dx>-.045)&(dy<-.032)
 thumb=smooth(.026,.043,dz)*smooth(.022,.007,dx)
 cut=.078-.025*thumb
 dist=np.maximum(0,-dy-cut)
 taper=smooth(.0,.072,dist)
 v[hand,1]=rest[h,1]+(dy+dist-.010*(1-np.exp(-dist/.016)))[hand]
 v[hand,0]=rest[h,0]+s*(dx*(1-taper)+(.031-.025*thumb)*taper)[hand]
 idx[hand]=[h,0,0,0];wt[hand]=[255,0,0,0]
 for f,(nm,xx,yy,zz,L,radius) in enumerate([('Index',30,77,35,73,9.0),('Middle',33,78,17,80,9.2),('Ring',33,77,-1,74,8.65),('Little',29,74,-17,60,7.4),('Thumb',5,47,36,59,10)]):
  prefix=('L' if s>0 else 'R')+nm
  base=rest[h]+np.array([s*xx,-yy,zz])*.001
  direction=norm(np.array([-.10*s,-1.,[.055,.005,-.038,-.12,.52][f]]))
  if f==4:direction=norm(np.array([-.24*s,-1.,.56]))
  length=.001*L;rad=radius*.001
  t=np.arange(96)[None,:];raise_amt=smooth(-.8,.68,mm(rots[h-1],norm(off[h]))[:,:,1])
  strength=(.5-.39*raise_amt)*[.78,.93,1.1,1.25,.8][f]+.045*np.sin(t*.086+f*.7+s)
  strength[2]*=.27;strength[5]*=.43
  if s<0:strength[4]=.18+.14*np.sin(.133*t+f*.74)
  strength=gf(strength,1.8,axis=1)
  spread=(.45+raise_amt)*[.066,.018,-.027,-.093,.12][f]
  if s<0:spread[4]+=.055*np.sin(t[0]*.13+f*.6)
  start=len(B);p=h
  for l,u in enumerate([0,.43,.76]):
   angle=strength*[.64,.85,.48][l]
   A=axis('z',-s*angle)
   if l==0:A=axis('x',-spread)@A
   if f==4:A=axis('x',angle*.78-spread*.64)@axis('z',-s*angle*.27)
   p=bone(prefix+str(l+1),p,base+direction*length*u,rots[p]@A)
  startv=len(extra);N=12
  e1=norm(np.cross(direction,[0.,0.,1.]));e2=np.cross(direction,e1)
  rings=[(-.09,.64),(0,1.05),(.13,1),(.32,.91),(.43,.96),(.55,.9),(.68,.83),(.76,.86),(.86,.81),(.93,.75),(.975,.57),(1,.28),(1.005,.005)]
  for u,width in rings:
   a1=smooth(.30,.55,u);a2=smooth(.64,.87,u);w0=smooth(-.08,.12,u)
   for a1r in np.arange(N)*np.pi*2/N:
    n=e1*np.cos(a1r)+e2*np.sin(a1r)
    pt=base+direction*length*u+n*rad*width
    normal=norm(n+direction*max(0,(u-.89)*14))
    add(pt,normal,[h,start,start+1,start+2],[1-w0,w0-a1,a1-a2,a2],[163,117,93])
  connect(startv,N,len(rings),0)
# inner sports liner, remove old flare
x,y,z=verts.T
sk=smooth(.7,.802,y)*smooth(1.01,.925,y)*smooth(.248,.210,abs(x))
v[:,0]*=1-.235*sk;v[:,2]*=1-.315*sk
v[:,1]=v[:,1]+.061*hem-.012*sk
tri=acc(5).reshape(-1,3);center=verts[tri].mean(1)
liner=(center[:,1]>.645)&(center[:,1]<.79)&(abs(center[:,0])<.232)
# procedural skirt. Suspended panels bend over the thighs, waist fixed to hips
nseg=16;rows=4;skbase=len(B)
hip=rots[0];origin=pos[0]
yaw=np.arctan2(hip[:,:,0,2],hip[:,:,2,2])
frame=axis('y',yaw)
knee=mm(inv(frame),.5*(pos[8]+pos[16])-origin)
flex=np.clip(np.arctan2(knee[:,:,2],-knee[:,:,1]),-.3,1.65)
squat=smooth(.3,1.22,flex)
accel=np.array([np.gradient(np.gradient(gf(q,3,axis=0),axis=0),axis=0)*(95*120/(c[3]-c[2]))**2 for q,c in zip(origin,clips)])
force=mm(inv(frame),np.array([0.,-9.81,0])-np.clip(accel,-7,7))
def ellipse(a,u):
 return np.array([(.143+.081*u**.56)*np.sin(a),.085-.325*u,(.120+.053*u**.58)*np.cos(a)])
for r in range(1,rows+1):
 u=r/rows
 for j0 in range(nseg):
  ang=j0*np.pi*2/nseg;si=np.sin(ang);co=np.cos(ang)
  local=ellipse(ang,u);at=local+rest[0]
  front=smooth(-.26,.76,co)
  target=np.broadcast_to(local,(10,96,3)).copy()
  target[:,:,0]+=squat*si*.022*u
  target[:,:,2]+=squat*(front*.224*min(1,(u/.80)**1.45)+.025*u)
  target[:,:,1]+=squat*front*(.169*np.sin(1.87*u)**2+.037*u-.061*u**8)
  target[:,:,1]+=squat*(1-front)*.023*u
  target[:,:,2]+=smooth(.13,.52,flex)*.044*u*front
  target[:,:,2]-=smooth(.15,.95,rv(hip)[:,:,0])*.036*max(0,-co)
  target=target*(1-.36*(r==1))+mm(inv(frame)@hip,local)*(.36*(r==1))
  wind=force.copy();wind[:,:,1]+=9.81
  simulated=spring(target,35-16*u,.76,wind*u*u*.75)
  q=target+np.clip(simulated-target,-.017,.017)
  lateral=smooth(.05,.56,co)*smooth(1.01,.76,co)
  early=smooth(.02,.47,flex)*(1-smooth(.52,1.,flex))
  q[:,:,2]+=lateral*(.020+.06*early)*min(u*2,1)
  q[:,:,1]+=lateral*(.040*squat*(1-u)**2+.044*early*u)
  q[:,:,0]+=si*lateral*(.011+.026*early)
  bone('Skirt_%02d_%d'%(j0,r),0,at,hip,origin+mm(frame,q))
startv=len(extra);N=128
for r in range(25):
 u=r/24;rr=min(rows-1,int(u*rows));dy=u*rows-rr
 for i in range(N):
  a0=i*2*np.pi/N;sector=int(i*nseg/N);dx=i*nseg/N-sector
  dr=np.array([np.sin(a0),0,np.cos(a0)])
  edge=np.array([np.cos(a0),0,-np.sin(a0)])
  fold=.0075*u**.90*np.cos(16*a0+.35*u)
  p=rest[0]+ellipse(a0,u)+dr*fold
  n=norm(dr+np.array([0,.26,0])+edge*1.0*u*np.sin(16*a0+.35*u))
  joints=[skbase+(k-1)*nseg+l%nseg if k else 0 for k in (rr,rr+1) for l in (sector,sector+1)]
  add(p,n,joints,[(1-dx)*(1-dy),dx*(1-dy),(1-dx)*dy,dx*dy],[239,239,237])
connect(startv,N,25,1)
bind=np.array(B,'f');m=np.concatenate([inv(np.stack(rots,2)),np.stack(pos,2)[:,:,:,None]],axis=3).astype('f')
assert np.isfinite(m).all()
m.tofile('./m3')
P,N,J,W,C=[np.array(z) for z in zip(*extra)]
W=np.rint(W*255).astype(int);W[np.arange(len(W)),W.argmax(1)]+=255-W.sum(1)
assert W.min()>=0
print('bones',len(B),'vertices',len(P))
buf=bytearray(open('./mesh','rb').read()[23*12:])
np.frombuffer(buf,'f',9*len(v),8).reshape(-1,9)[:,:3]=v
np.frombuffer(buf,'u1',8*len(v),8+36*len(v)).reshape(-1,8)[:]=np.c_[idx,wt]
with open('./mesh3','wb') as out:
 bind.tofile(out);out.write(buf)
 T=np.vstack(faces[:2]);np.array([len(P),T.size],'i').tofile(out);np.c_[P,N,C].astype('f').tofile(out);np.c_[J,W].astype('u1').tofile(out);T.astype('i').tofile(out)
