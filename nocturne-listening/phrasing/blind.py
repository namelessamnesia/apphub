"""Build anonymous mono FLAC clips. Never trim internal gaps or change tempo."""
from pathlib import Path
from scipy.io import wavfile
import numpy as np
import subprocess, random, sys, json

android,out,control=map(Path,sys.argv[1:4])
out.mkdir(exist_ok=True)
rng=random.Random(653)
key={}
for group,files in {
    '01':[android/f'stock-ab-16-5-{tag}.wav' for tag in ('base','restored')] +
         [Path('piper-samples/piper-5.wav'),Path('sampled-samples/sampled-5.wav')],
    '02':[android/f'stock-ab-15-{i}-restored.wav' for i in (2,3)],
    '03':[android/f'stock-ab-16-1-{tag}.wav' for tag in ('base','colour','restored')],
    '04':[android/f'stock-ab-17-4-{tag}.wav' for tag in ('base','restored')]+[Path('piper-samples/piper-4.wav')],
    '05':[path/'stock-ab-16-5-restored.wav' for path in (control,android)],
    '06':[android/'stock-bridge-0.wav']
}.items():
    rng.shuffle(files)
    for tag,file in zip('ABCD',files):
        hz,x=wavfile.read(file)
        if group=='06':
            other,y=wavfile.read(android/'stock-bridge-1.wav')
            assert hz==other
            x=np.concatenate((x,y))
        assert x.ndim==1 and x.dtype==np.int16
        x=x.astype(float)/32768
        active=np.where(abs(x)>abs(x).max()*.008)[0]
        x=x[max(0,active[0]-hz//5):active[-1]+hz//5+1]
        frame=hz//50
        power=(x[:len(x)//frame*frame].reshape(-1,frame)**2).mean(1)
        rms=np.sqrt(power[power>power.max()*.001].mean())
        gain=min(.068/rms,.94/abs(x).max())
        name=group+tag
        y=np.rint(x*gain*32767).astype('<i2')
        subprocess.run(['ffmpeg','-v','error','-y','-f','s16le','-ar',str(hz),'-ac','1','-i','-',
            '-c:a','flac',str(out/(name+'.flac'))],input=y.tobytes(),check=True)
        key[name]=[str(file) if group=="05" else file.name,round(gain,4)]
(out/'key.json').write_text(json.dumps(key,indent=2)+'\n')
