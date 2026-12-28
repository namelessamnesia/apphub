from metrics import *
from scipy.signal import stft,istft
from scipy.ndimage import gaussian_filter
vc=net('colour')
def soft(x,slot):
 S=spec(np.pad(x,(5120,5120+(-len(x))%256)))
 source=np.array(pack['bases'][0],'f').reshape(1,256,1)
 target=np.array(pack['vectors'][slot],'f').reshape(1,256,1)
 y=vc.run(None,dict(spec=S,source=source,target=.74*target+.26*source,noise=np.random.default_rng(321).standard_normal((1,192,S.shape[2])).astype('f')))[0].ravel()[5120:5120+len(x)]

 def energy(a):return (a[:len(a)//220*220].reshape(-1,220)**2).sum(1)
 a,b=energy(x),energy(y)
 v=np.clip((.25*energy(np.diff(x,prepend=x[0]))/(a+1e-9)-.088)/.19,0,1)*np.clip(.9*np.sqrt(a*b.mean()/a.mean()/(b+1e-10))-1,0,.72)
 v[(a<a.mean()*.0025)|(b<b.mean()*.0008)]=0
 y*=1+np.interp(np.arange(len(y)),np.arange(len(v))*220+110,np.convolve(v,[.2,.6,.2],'same'),left=0,right=0)
 return y
def alternatives(x,y):
 def fft(a):return stft(a,R,nperseg=1024,noverlap=768)[2]
 def inv(a):return istft(a,R,nperseg=1024,noverlap=768)[1][:len(x)]
 X,Y=fft(x),fft(y)
 def env(a):return np.sqrt(gaussian_filter(abs(a)**2,(6,2))+1e-10)
 ex,ey=env(X),env(Y)
 power=np.sum(abs(X)**2,axis=0)
 upper=np.sum(abs(X[120:])**2,axis=0)
 mask=gaussian_filter1d(np.clip((upper/(power+1e-9)-.14)*3,0,1)*(power>power.max()*.0003),.85)
 restored=inv(Y*(1-mask)+X*mask)
 alt=inv(X*np.clip(ey/ex,.45,2.2)**(.75*(1-mask)))
 return restored,alt
def features(x):
 hz=pm.Sound(x,R).to_pitch_ac(time_step=.01,pitch_floor=65,pitch_ceiling=295).selected_array['frequency']
 power=np.sqrt(np.mean(x[:len(x)//220*220].reshape(-1,220)**2,axis=1))
 return hz,power
out=[]
target=pack['vectors'][1]
for i in [1,2,4]:
 x=np.load(f'private/measure1D{i}.npz')['x'];y=sf.read('private/1-D'+str(i)+'.wav',dtype='float32')[0];assert len(x)==len(y)
 a,b=alternatives(x,y)
 f,r=features(x)
 for k,z in enumerate([x,y,soft(x,1),a,b]):
  hz,p=features(z);v=(hz>0)&(f>0)
  print(i,k,round(np.median(abs(12*np.log2(hz[v]/f[v]))),2),round(np.mean((hz>0)!=(f>0)),3),round(np.corrcoef(p,r)[0,1],3),round(cos(embed(z),target),3),flush=True)
  out.extend([z*.04/np.sqrt(np.mean(z*z)),np.zeros(R//2)])
 out.append(np.zeros(R))
z=np.concatenate(out)
sf.write("VC-five.wav",z/max(1,np.max(abs(z))*1.01),R)
