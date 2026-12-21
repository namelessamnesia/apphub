from pilot import *
def smooth(l,h,x):
 u=np.clip((x-l)/(h-l),0,1);return u*u*(3-2*u)
j,w=np.load('skin.npz')['idx'],np.load('skin.npz')['wt']/255.
v=acc(0); x,y,z=v.T.copy()
# lower hem, preserve welds
hem=smooth(.59,.80,y)*smooth(.975,.805,y)*smooth(.24,.21,abs(x))
v[:,1]-=.061*hem
v[:,2]+=.009*hem*smooth(.02,.096,z)
W=np.zeros((len(j),29));np.add.at(W,(np.arange(len(j))[:,None],j),w)
m=np.zeros((10,96,29,4,3),'f')
m[:,:,:23]=np.fromfile('./pilot','f').reshape(10,96,23,4,3)
names=[];parents=list(par);bind=list(rest)
for h,s in [(14,1),(22,-1)]:
 b=len(bind)
 for name,p,delta in [('Fingers',h,[s*.031,-.083,.01]),('FingerTips',b,[s*.029,-.118,.012]),('Thumb',h,[.004*s,-.047,.038])]:
  names.append(('L' if s==1 else 'R')+name);parents.append(p);bind.append(rest[h]+delta)
 dx,dy,dz=(v-rest[h]).T
 thumb=smooth(.012,.04,dz)*smooth(.025,.008,s*dx)*smooth(.025,.07,-dy)
 curl=smooth(.057,.103,-dy);tip=smooth(.102,.133,-dy)
 a0=W[:,h].copy()
 W[:,b+2]=a0*thumb;W[:,b]=a0*(1-thumb)*curl*(1-tip);W[:,b+1]=a0*(1-thumb)*curl*tip; W[:,h]=a0*(1-thumb)*(1-curl)
 print(names[-3:],W[:,b:b+3].sum(0))
bind=np.array(bind,'f')
for k,c in enumerate(clips):
 M=inv(m[k,:,:,:3]).copy();Y=m[k,:,:,3]
 t=np.arange(96);dt=(c[3]-c[2])/120/95
 if k in (6,9):
  lean=np.clip(-M[:,2,2,1],0,.75)
  correction=rot('x',lean*.32)
  for i in [2,3,4,11,12,13,14,19,20,21,22]:M[:,i]=correction@M[:,i]
 # Lag and gravity on ponytail
 delayed=filt(M[:,4],2)[np.maximum(t-round(.066/dt),0)]
 M[:,5]=delayed@soft(inv(delayed)@M[:,4],.55)
 M[:,5]=soft(M[:,5],.79)
 M[:,6]=soft(delayed,.52)
 if k==0:
  bend=smooth(.12,1.55,R.from_matrix(delayed).as_rotvec()[:,0])
  M[:,5]=soft(M[:,5],1-.10*bend)@rot("z",bend*.36)
  M[:,6]=rot("z",bend*.31)@soft(M[:,6],1-.35*bend)
 for h,s,b in [(14,1,23),(22,-1,26)]:
  if k==7 and s==1:
   fore=M[:,h-1]@norm(off[h]);upper=M[:,h-2]@norm(off[h-1])
   relax=smooth(.1,.7,(M[:,h-2]@norm(off[h-1]))[:,1])
   swingback=soft(swing(fore,upper),.39*relax)
   M[:,h-1]=swingback@M[:,h-1];M[:,h]=swingback@M[:,h]
  up=(M[:,h-1]@norm(off[h]))[:,1]
  lift=smooth(-.75,.6,up)
  if k==4 and s==-1:
   M[:,h]=M[:,h]@rot('x',.25*lift)
  # passive follow-through limited in the forearm frame
  late=M[np.maximum(t-max(1,round(.04/dt)),0),h]
  rv=R.from_matrix(inv(M[:,h])@late).as_rotvec()
  M[:,h]=M[:,h]@R.from_rotvec(np.clip(rv*.46,-.105,.105)).as_matrix()
  strength=np.clip(.64-.51*lift+.12*np.sin(t/16+s*.4),.06,.95)
  if k==2:strength*=.4
  if k==0:strength*=.72
  if k==5:strength*=.52
  M[:,b]=M[:,h]@rot('z',-s*(.30*strength-.055))
  M[:,b+1]=M[:,b]@rot('z',-s*(.36*strength-.09))
  M[:,b+2]=M[:,h]@rot('x',.22*strength-.135)
 for i in range(1,29):
  p=parents[i];Y[:,i]=Y[:,p]+M[:,p]@(bind[i]-bind[p])
 m[k,:,:,:3]=inv(M)
idx=np.argsort(-W,axis=1)[:,:4];wt=np.take_along_axis(W,idx,axis=1)
wt=np.rint(255*wt/wt.sum(1,keepdims=True)).astype(int);wt[:,0]+=255-wt.sum(1);idx[wt==0]=0
assert wt.min()>=0 and (wt.sum(1)==255).all() and np.isfinite(m).all()
idx=idx.astype('u1');wt=wt.astype('u1')
m.tofile('./m2')
buf=bytearray(open('./mesh','rb').read()[23*12:])
np.frombuffer(buf,'f',9*len(v),8).reshape(-1,9)[:,:3]=v
np.frombuffer(buf,'u1',8*len(v),8+36*len(v)).reshape(-1,8)[:]=np.c_[idx,wt]
open('./mesh2','wb').write(bind.tobytes()+buf)
