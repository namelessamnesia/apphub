from metrics import *
def get(slot,k,i):
 z=np.load(f'private/measure{slot}{k}{i}.npz')
 return str(z['s']),z['d']*12.5,z['x']
def db(x):return 10*np.log10(1e-10+np.mean(x*x))
for slot,path in enumerate(['private/0-','private/1-','private/2-']):
 for k in 'BD':
  stressed=[];weak=[];syll=[];final=[];tails=[];same=[];f0=[]
  for i in range(9):
   s,d,x=get(slot,k,i)
   same.append(np.array_equal(d,get(slot,'B',i)[1]))
   time=np.rint(np.r_[0,d.cumsum()]*R/1000).astype(int)
   ix=[j for j,c in enumerate(s) if c in 'аоуыиэяёюе']
   for j in ix:
    (stressed if s[j-1]=='+' else weak).append(d[j])
   syll.extend(np.diff(time[ix])*1000/R)
   if i in [0,2,3,4]:
    y=sf.read(path+k+str(i)+'.wav')[0]
    j=len(s)-3;final.append(d[j])
    seg=slice(time[j],time[j+1])
    tails.append((db(y[seg])-db(y))-(db(x[seg])-db(x)))
   if i in [1,5,6,8]:
    f0.append(round(calc(x)[0],1))
  print(slot,k,'unchanged',sum(same),'vowels',np.median(stressed),np.median(weak),'interval',np.round(np.percentile(syll,[10,50,90])),'final',final,'tailDelta',np.round(tails,1),'pitch',f0)
