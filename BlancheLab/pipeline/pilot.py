from cap import *
from scipy.interpolate import CubicSpline
clips=[('Fold',20,1878,2037,'Наклон вперёд'),('Point',24,56,273,'Рука в сторону'),('Press',24,879,1102,'Руки вперёд'),('Turn',20,635,893,'Поворот корпуса'),('Wave',24,1352,1576,'Приветствие'),('Open',20,3810,4068,'Руки в стороны'),('Victory',20,2050,2220,'Победа'),('Side',6,2295,2660,'Боковой наклон'),('Squat',6,1050,1310,'Полуприсед'),('Reach',20,1720,1910,'Вытяжение вверх')]
par=np.array([next((j for j,q in enumerate(a['nodes'][3:]) if i+3 in q.get('children',[])),-1) for i in range(23)])
off=rest-rest[par];off[0]=rest[0]
def norm(v):return v/np.maximum(np.linalg.norm(v,axis=-1,keepdims=True),1e-9)
def mul(m,x):return (m@x[...,None])[...,0]
def rot(ax,u):return R.from_euler(ax,np.asarray(u)[...,None]).as_matrix()
def inv(m):return m.swapaxes(-1,-2)
def swing(a,b):
 a,b=np.broadcast_arrays(norm(a),norm(b));return R.from_quat(np.c_[np.cross(a,b),1+(a*b).sum(-1)]).as_matrix()
def soft(m,w):return R.from_rotvec(R.from_matrix(m).as_rotvec()*np.asarray(w)[...,None]).as_matrix()
def filt(m,dev):
 q=R.from_matrix(m).as_quat();q[1:]*=np.cumprod(np.where((q[:-1]*q[1:]).sum(1)<0,-1,1))[:,None]
 return R.from_quat(gf(q,dev,axis=0)).as_matrix()
def make(c,N=96):
 name,k,start,stop,title=c;b=np.load('14_%02d.npz'%k)
 t=np.linspace(start,stop,N);pad=max(1,start-24);sl=slice(pad,stop+24);raw=b['m'][sl];p=gf(b['p'][sl],4,axis=0)
 def samp(y):return CubicSpline(np.arange(len(y)),y)(t-pad)
 def mat(i,sm=4):return R.from_matrix(samp(filt(raw[:,i],sm))).as_matrix()
 P=samp(p);M=np.tile(np.eye(3),(N,23,1,1));Y=np.zeros((N,23,3))
 M[:,0]=mat(0);M[:,1]=mat(12);M[:,2]=mat(13);M[:,3]=mat(15);M[:,4]=mat(16)@rot('x',-.20)
 M[:,5]=M[:,4];M[:,6]=soft(M[:,4],.58)
 hips=P[:,0]-.5*(P[:,4]+P[:,9])
 root=hips*.05
 root[:,1]=.925+(P[:,0,1]-17.8)*.049
 if name=='Squat':root[:,1]=.921+(P[:,0,1]-17.7)*.026;root[:,2]-=.143*np.clip((17.7-P[:,0,1])/9.,0,1)
 elif name in ('Victory','Reach','Fold'):root[:,1]=.91+(P[:,0,1]-17.35)*.05
 Y[:,0]=root
 anchors=[]
 for s,h,leg in [(1,7,2),(-1,15,7)]:
  ankle=np.median((P[:,leg+2]-0.5*(P[:,4]+P[:,9]))*.05,axis=0);ankle[1]=rest[h+2,1]+.002
  ankle[0]=s*max(abs(ankle[0]),.104)
  anchors.append(ankle)
  hip=Y[:,0]+M[:,0]@off[h];length=sum(np.linalg.norm(off[i]) for i in [h+1,h+2])-.002
  dh=hip-ankle
  root[:,1]=np.minimum(root[:,1],ankle[1]+np.sqrt(length**2-dh[:,0]**2-dh[:,2]**2)-(M[:,0]@off[h])[:,1])
 root[:,1]=gf(root[:,1],1)-.001;Y[:,0]=root
 for (s,h,leg,arm),ankle in zip([(1,7,2,18),(-1,15,7,25)],anchors):
  hip=root+M[:,0]@off[h];d=ankle-hip;u=norm(d)
  l1,l2=np.linalg.norm(off[h+1:h+3],axis=1);L=np.linalg.norm(d,axis=1,keepdims=True);along=(l1*l1-l2*l2+L*L)/(2*L)
  toe=P[:,leg+3]-P[:,leg+2];yaw=np.clip(np.median(np.arctan2(toe[:,0],toe[:,2])),-.55,.55)
  knee=P[:,leg+1]-.5*(P[:,leg]+P[:,leg+2]);knee[:,1]=0
  pole=gf(knee,2,axis=0)+np.array([.45*s,0,1.65])
  if name=='Squat':pole=np.tile([.2*s,0.,1.],(N,1))
  joint=hip+u*along+norm(pole-u*(pole*u).sum(1,keepdims=True))*np.sqrt(np.maximum(0,l1*l1-along**2))
  for j,v in [(h,joint-hip),(h+1,ankle-joint)]:
   base=rot('y',yaw*.8)
   M[:,j]=swing(base@off[j+1],v)@base
  M[:,h+2]=M[:,h+3]=rot('y',yaw)
  sh=h+4
  collar=mat(arm-1)
  M[:,sh]=M[:,2]@soft(inv(M[:,2])@collar,.85)
  for j,f in [(sh+1,arm),(sh+2,arm+1)]:
   base=swing(off[j+1][None],np.array([[s,0.,0.]]))[0]
   M[:,j]=mat(f)@base
  chest=M[:,2]
  upper=M[:,sh+1];fore=M[:,sh+2]
  direction=mul(upper, np.tile(norm(off[sh+2]),(N,1)))
  local=mul(inv(chest),direction)
  rise=np.clip((local[:,1]+.65)/1.55,0,1)
  M[:,sh]=chest@rot('z',s*(.64*rise))@rot('y',-s*.24*local[:,2])
  # Use rotation-minimizing swing and a fraction of the measured axial roll.
  for j in [sh+1,sh+2]:
   parent=M[:,j-1];v=off[j+1];goal=M[:,j]@v
   base=swing(parent@v,goal)@parent
   M[:,j]=base@soft(inv(base)@M[:,j],.28 if j==sh+1 else .56)
  fore=M[:,sh+2]
  hand=mat(arm+2,7)@swing(np.array([[s*.17,-1.,.1]]),np.array([[s,0.,0.]]))[0]
  delta=R.from_matrix(inv(fore)@hand).as_rotvec()
  M[:,sh+3]=fore@R.from_rotvec(delta*np.minimum(.42,.235/(np.linalg.norm(delta,axis=1,keepdims=True)+1e-6))).as_matrix()
 for j in range(1,23):Y[:,j]=Y[:,par[j]]+M[:,par[j]]@off[j]
 return np.concatenate([inv(M),Y[:,:,None]],axis=2).astype('f')
if __name__=='__main__':
 frames=np.stack([make(c) for c in clips]);frames.tofile('./pilot')
 print(frames.shape)
