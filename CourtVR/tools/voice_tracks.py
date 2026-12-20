"""Build compact 50 Hz jaw/round/spread tracks from the final Vorbis recordings."""
from pathlib import Path
import base64, json, subprocess, sys
import numpy as np
root=Path(sys.argv[1])
cues=json.loads((root/'marks.json').read_text())
data=json.loads((root/'lines.json').read_text())
out=['extends RefCounted','const CLIPS={']
for key in data:
    y=np.frombuffer(subprocess.check_output(['ffmpeg','-v','error','-i',str(root/(key+'.ogg')),'-ac','1','-ar','16000','-f','f32le','-']),dtype='<f4')
    z=np.pad(y,(0,320-len(y)%320))
    env=np.sqrt(np.mean(z.reshape(-1,320)**2,axis=1))
    a=np.clip((env-.003)/np.percentile(env,93),0,1)**.56
    t=np.arange(len(a))*.02+.035
    jaw=.13*a
    roundness=np.zeros_like(t)
    spread=np.zeros_like(t)
    shut=np.zeros_like(t)
    for c,start,end in cues[key]:
        def weight(radius):
            return np.clip(1-np.maximum(0,np.maximum(start-t,t-end))/radius,0,1)
        if c in 'аояеёиэыу ю'.replace(' ',''):
            jaw=np.maximum(jaw,weight(.067)*(.95 if c in 'ая' else .73 if c in 'оёэ' else .5))
        if c in 'оёуюшжч':
            roundness=np.maximum(roundness,weight(.080)*(.90 if c in 'ую' else .63 if c in 'оё' else .31))
        if c in 'еиэы':
            spread=np.maximum(spread,weight(.064)*.92)
        if c in 'бпм':
            shut=np.maximum(shut,weight(.035))
    raw=np.column_stack([(.72*jaw+.28*a)*(.35+.65*a)*(1-shut),roundness*(1-shut),spread*(1-roundness)])
    raw[a==0]=0
    smooth=np.array([np.convolve(x,[.2,.6,.2],mode='same') for x in raw.T]).T
    track=base64.b64encode((np.clip(smooth,0,1)*255).round().astype('uint8').tobytes()).decode()
    out.append(f'	"{key}":[preload("res://voice/{key}.ogg"),"{track}"],')
out.append('}')
(root.parent/'BlancheLines.gd').write_text('\n'.join(out)+'\n')
