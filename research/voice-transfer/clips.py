from metrics import *
import time
pack=json.load(open("Nocturne-six.nvoice"))
for label,idx in [('Six-timbre',0),('Six-question',1),('Six-long',2)]:
 out=[]
 for i,actor in enumerate(pack['defaults']):
  path=f'knn{i}{idx}.npy'
  for z in [np.load(f'base{actor}{idx}{i}.npy'),np.load(path)]:
   out.extend([z*.04/np.sqrt(np.mean(z*z)),np.zeros(int(.42*R))])
  out.append(np.zeros(int(.72*R)))
 z=np.concatenate(out)
 sf.write(label+'.wav',z/max(1,np.max(abs(z))*1.02),R)
 print(label,len(z)/R)


out=[]
for i,a in enumerate(pack['defaults']):
 for file in [f'base{a}1{i}.npy',f'knn{i}1.npy',f'hybrid{i}1.npy']:
  z=np.load(file)
  out.extend([z*.04/np.sqrt(np.mean(z*z)),np.zeros(int(R*.42))])
 out.append(np.zeros(int(.72*R)))
x=np.concatenate(out)
sf.write('Six-ABC.wav',x/max(1,np.max(abs(x))*1.03),R)
