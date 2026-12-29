"""Factorized Gaussian transport with phonetic retrieval. Desktop experiment."""
from adaptive import feats,torch,np,json,resample_poly
from guard2 import pitch
def track(x,n):
 t,h=pitch(x);u=(np.arange(n)+.5)*.02
 a=np.interp(u,t,h)
 return torch.tensor(np.where(a>60,12*np.log2(np.maximum(60,a)/np.median(h[h>0])),0),dtype=torch.float32),torch.tensor(a>60)

def transport(source, bank, k=16):
    # Same axis order for both distributions. Fit only on calibration prompts.
    order=source.std(0).argsort(descending=True)
    def moments(x):
        v=x[:,order].double().reshape(len(x),-1,k).transpose(0,1)
        m=v.mean(1,keepdim=True)
        cov=(v-m).transpose(1,2)@(v-m)/(len(x)-1)
        ridge=cov.diagonal(dim1=1,dim2=2).mean(1).clamp_min(1.e-10)*.015
        return m,cov+ridge[:,None,None]*torch.eye(k)
    def power(x,p):
        w,u=torch.linalg.eigh(x)
        return (u*w.clamp_min(1.e-20).pow(p)[:,None,:])@u.transpose(1,2)
    mu,a=moments(source)
    nu,b=moments(bank)
    h=power(a,.5)
    inv=power(a,-.5)
    transform=inv@power(h@b@h,.5)@inv
    return torch.cat([order[None],order.argsort()[None],mu.reshape(1,-1),nu.reshape(1,-1),transform.reshape(16,1024)]).float()

@torch.inference_mode()
def build():
    pack=json.load(open('Nocturne-six.nvoice'))
    src={}
    for i,actor in enumerate(pack['defaults'][:6]):
        if actor not in src:
            src[actor]=torch.cat([feats(np.load(f'signal{actor}{n}.npz')['x']) for n in range(3)])
        wav=np.load(f'set{i}.npz')['wav'][:-2][:10]
        parts=[feats(y) for y in wav]
        bank=torch.cat(parts)
        p=transport(src[actor],bank)
        h,v=[torch.cat(t) for t in zip(*(track(y,len(part)) for y,part in zip(wav,parts)))]
        bank=torch.cat([bank,h[:,None],v[:,None]],1)
        assert torch.isfinite(bank).all() and torch.isfinite(p).all()
        with open(f'slot{i}.bin','wb') as out:
            p.numpy().astype('<f4').tofile(out)
            bank.numpy().astype('<f4').tofile(out)
        print(i,len(bank),flush=True)

if __name__=='__main__':
    build()

