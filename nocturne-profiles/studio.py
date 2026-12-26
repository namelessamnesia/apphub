"""Offline profile preparation. Requires Python 3.12, ffmpeg, numpy and onnxruntime. No requests or telemetry."""
from pathlib import Path
import argparse, json, subprocess, wave
import numpy as np
import onnxruntime as ort

RATE=22050
WIN=np.hanning(1025)[:-1].astype(np.float32)
def decode(file):
    p=subprocess.run(['ffmpeg','-v','error','-nostdin','-i',str(Path(file).resolve()),'-vn','-ac','1',
        '-ar',str(RATE),'-t','32','-f','s16le','-'],check=True,stdout=subprocess.PIPE)
    return np.frombuffer(p.stdout,'<i2').astype('f')/32768

def spec(pcm):
    buf=np.pad(pcm,(384,384),'reflect')
    frames=np.lib.stride_tricks.sliding_window_view(buf,1024)[::256]
    fft=np.fft.rfft(frames*WIN,axis=-1)
    return np.ascontiguousarray(np.sqrt(abs(fft)**2+1e-6).T[None],np.float32)

def model(name):
    path=Path(__file__).with_name(name+'.onnx')
    opts=ort.SessionOptions()
    opts.intra_op_num_threads=3
    return ort.InferenceSession(str(path), opts,providers=['CPUExecutionProvider'])

def profile(net,samples):
    values=[]
    for f in samples:
        pcm=decode(f)
        if not 4*RATE<=len(pcm)<=30*RATE or np.max(abs(pcm))<.03 or np.mean(abs(pcm)>.99)>.005:
            raise ValueError('Use 4–30 s of clear, unclipped speech per file.')
        values.append(net.run(None,{'spec':spec(pcm)})[0].reshape(256))
    value=np.mean(values,axis=0)
    if not np.all(np.isfinite(value)) or not .01<np.linalg.norm(value)<1000:raise ValueError('Invalid profile')
    return value

def convert(net,pcm,src,dst):
    x=spec(pcm)
    noise=np.random.default_rng(321).standard_normal((1,192,x.shape[-1])).astype('f')
    y=net.run(None,dict(spec=x,source=np.asarray(src,'f').reshape(1,256,1),target=np.asarray(dst,'f').reshape(1,256,1),noise=noise))[0].reshape(-1)
    if not np.all(np.isfinite(y)) or np.max(abs(y))<1e-4:raise ValueError('Empty audio')
    return y

def save(file,y):
    scale=min(.90/max(.0001,np.max(abs(y))),.12/max(.0001,np.mean(y*y)**.5))
    with wave.open(str(file),'wb') as w:
        w.setparams((1,2,RATE,0,'NONE','NONE'))
        w.writeframes(np.round(y*scale*32767).astype('<i2').tobytes())

def main():
    p=argparse.ArgumentParser(description='Use recordings only with the speaker’s permission. Output is private.')
    p.add_argument('--one',nargs='+',required=True,type=Path)
    p.add_argument('--two',nargs='+',required=True,type=Path)
    p.add_argument('--three',nargs='+',type=Path)
    p.add_argument('--names',nargs='+',required=True)
    p.add_argument('--bases',nargs=2,required=True,type=Path,help='Nocturne voice-11.wav and voice-13.wav')
    p.add_argument('--out',type=Path,default=Path('family.nvoice'))
    p.add_argument('--preview',action='store_true')
    args=p.parse_args()
    net=model('profile')
    clips=[args.one,args.two]+([args.three] if args.three else [])
    if len(args.names)!=len(clips):p.error('One name per person required')
    users=[profile(net,s) for s in clips]
    bases=[profile(net,[f]) for f in args.bases]
    data={'format':'nocturne.openvoice.v2.1','names':args.names,'vectors':[v.tolist() for v in users],
          'bases':[v.tolist() for v in bases]}
    args.out.write_text(json.dumps(data,ensure_ascii=False,allow_nan=False),encoding='utf-8')
    if args.preview:
        converter=model('colour')
        for i,user in enumerate(users):
            for j,base in enumerate(bases):
                output=args.out.with_name('preview-%d-%d.wav'%(i+1,j+1))
                save(output,convert(converter,decode(args.bases[j]),base,user))
if __name__=='__main__':main()
