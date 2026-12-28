"""Factorized Gaussian transport with phonetic retrieval. Desktop experiment."""
from adaptive import feats,g,torch,np,json,resample_poly,track,envelope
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
    def apply(x):
        v=x[:,order].double().reshape(len(x),-1,k).transpose(0,1)
        y=(v-mu)@transform+nu
        return y.transpose(0,1).reshape(x.shape)[:,order.argsort()].float()
    return apply

@torch.inference_mode()
def main():
    pack=json.load(open('Nocturne-six.nvoice'))
    cache={}
    for i,actor in enumerate(pack['defaults']):
        if actor not in cache:
            cache[actor]=[np.load(f'signal{actor}{n}.npz')['x'] for n in range(6)]
            cache[actor,'f']=[feats(x) for x in cache[actor]]
        data=cache[actor,'f']
        bank=torch.cat([feats(y) for y in np.load(f'set{i}.npz')['wav'][:-2][:10]])
        apply=transport(torch.cat(data[:3]),bank)
        norm=torch.nn.functional.normalize
        for n in range(3,6):
            x=cache[actor][n]
            X=data[n]
            Y=apply(X)
            sim=norm(.45*X+.55*Y)@norm(bank).T
            nearest=bank[sim.topk(4,dim=1).indices].mean(1)
            _,v=track(x,len(X))
            w=torch.where(v,.42,.68)[:,None]
            Z=nearest*(1-w)+Y*w
            raw=g(Z[None]).squeeze().numpy()
            np.save(f'map{i}{n}.npy',envelope(x,resample_poly(raw,441,320)))
            print(i,n,flush=True)
if __name__=='__main__':
    main()

