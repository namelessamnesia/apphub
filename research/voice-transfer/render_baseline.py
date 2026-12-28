"""Render missing OpenVoice baseline clips from existing held-out Silero waveforms."""
from metrics import *
pack=json.load(open('Nocturne-six.nvoice'))
vc=net('colour')
def convert(x,actor,slot):
    S=spec(np.pad(x,(5120,5120+(-len(x))%256)))
    y=vc.run(None,dict(spec=S,source=np.array(pack['bases'][actor],'f').reshape(1,256,1),target=np.array(pack['vectors'][slot],'f').reshape(1,256,1),noise=np.random.default_rng(321).standard_normal((1,192,S.shape[2])).astype('f')))[0].ravel()[5120:5120+len(x)]
    def energy(a):return (a[:len(a)//220*220].reshape(-1,220)**2).sum(1)
    a,b=energy(x),energy(y)
    v=np.clip((.25*energy(np.diff(x,prepend=x[0]))/(a+1e-9)-.088)/.19,0,1)*np.clip(.9*np.sqrt(a*b.mean()/a.mean()/(b+1e-10))-1,0,.72)
    v[(a<a.mean()*.0025)|(b<b.mean()*.0008)]=0
    y*=1+np.interp(np.arange(len(y)),np.arange(len(v))*220+110,np.convolve(v,[.2,.6,.2],'same'),left=0,right=0)
    return y
for slot,actor in enumerate(pack['defaults']):
    for n in range(3,6):
        file=f'base{actor}{n}{slot}.npy'
        if not os.path.exists(file):
            x=np.load(f'signal{actor}{n}.npz')['x']
            np.save(file,convert(x,actor,slot))
            print('rendered',slot,n,flush=True)
