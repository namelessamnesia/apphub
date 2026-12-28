from metrics import *
for slot,path in enumerate(['private/0-','private/1-','private/2-']):
 a=[]
 for i in range(9):
  try:t=np.load(f'private/test{slot}_{i}.npz')
  except:break
  d=t['d'];o=np.load(f'private/measure{slot}D{i}.npz')['d']
  if i>4:continue
  y=t['y'];prev=t['old'];z=sf.read(path+'D'+str(i)+'.wav')[0]
  j=np.rint(np.r_[0,d.cumsum()]*R/80).astype(int)
  seg=slice(j[-4],j[-3])
  a.append([sum(d!=o),len(y)/len(z),calc(z)[3],calc(y)[3],10*np.log10((np.sum(y[seg]**2)+1e-10)/(np.sum(prev[seg]**2)+1e-10)),np.max(abs(y))])
 if a: print(slot,np.round(a,2),np.round(np.median(a,0),2))
