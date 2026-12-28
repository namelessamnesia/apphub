"""Inspect the delivered six triplets. No speech or reference data is exported."""
import subprocess
import sys
import numpy as np
from scipy.ndimage import binary_closing, label

def inspect(x, rate=22050):
    if not np.isfinite(x).all() or not np.any(x):
        raise ValueError("empty or nonfinite audio")
    hop=round(rate*.01)
    frames=x[:len(x)//hop*hop].reshape(-1,hop)
    energy=np.mean(frames**2,axis=1)
    active=binary_closing(np.pad(energy>energy.max()*1e-4,12),iterations=12)[12:-12]
    tags,count=label(active)
    runs=[np.flatnonzero(tags==j) for j in range(1,count+1)]
    runs=[q for q in runs if len(q)>=35]
    if len(runs)!=18:
        raise ValueError(f"expected 18 phrases, got {len(runs)}")
    results=[]
    for q in runs:
        z=frames[q].reshape(-1)
        # A common clock relative to each detected onset, not annotated phonemes.
        p=np.abs(np.fft.rfft(frames[q]*np.hanning(hop)))**2
        f=np.fft.rfftfreq(hop,1/rate)
        band=p[:,(f>=2800)&(f<=7500)].sum(axis=1)
        low=p[:,(f>=100)&(f<=1500)].sum(axis=1)
        voiced_level=np.percentile(low,90)
        hiss=(band>low)&(band>voiced_level*1.e-3)
        tail=hiss[-30:]
        if not tail.any():
            raise ValueError('no detectable terminal frication')
        last=len(hiss)-1-np.argmax(hiss[::-1])
        ratio=10*np.log10((np.sum(band[last-14:last+1])+1.e-12)/(15*voiced_level+1.e-12))
        residual=(len(hiss)-1-last)*hop*1000/rate
        results.append([q[0]*hop/rate, len(z)/rate, 10*np.log10(np.mean(z*z)), tail.sum()*hop*1000/rate,ratio,residual])
    return np.array(results).reshape(6,3,6)

def trial(x, data, rate=22050):
    """Only for separated test questions ending in a known fricative."""
    out=x.copy()
    hop=round(rate*.01)
    for i,group in enumerate(data):
        # First position is the control. Never process it.
        for j,row in enumerate(group[1:],1):
            start,duration,rms,hiss,_,residual=row
            if hiss<80 or residual<90:
                continue
            end=round((start+duration)*rate)
            boundary=end-round(residual*rate/1000)
            # Protect ~60 ms beyond the detected last high-band frame.
            begin=boundary+6*hop
            test=x[begin:end].reshape(-1,hop)
            levels=10*np.log10((test**2).mean(1)+1e-15)-rms
            if levels.max()>-18:
                continue
            # Fade down by at most 12 dB then restore in the inter-clip gap.
            stop=end+4*hop
            if stop>len(x) or np.max(abs(x[end:stop]))>10**((rms-16)/20):
                continue
            phase=np.linspace(0,np.pi,3*hop)
            edge=1-.375*(1-np.cos(phase))
            gain=np.full(stop-begin,.25)
            gain[:len(edge)]=edge
            gain[-len(edge):]=edge[::-1]
            out[begin:stop]*=gain
            assert np.array_equal(out[round(start*rate):begin],x[round(start*rate):begin])
            delta=10*np.log10(np.sum(out[begin:end]**2)/np.sum(x[begin:end]**2))
            print('changed',i+1,j+1,round(delta,2),'dB after guard')
    return out

def export_pairs(path,x,y,data,rate=22050):
    import wave
    clips=[]
    for start,duration,*_ in data.reshape(-1,6):
        lo=round((start-.04)*rate)
        hi=round((start+duration+.12)*rate)
        if lo<0 or hi>len(x):
            raise ValueError("insufficient clip margins")
        if np.array_equal(x[lo:hi],y[lo:hi]):
            continue
        for source in [x,y]:
            clips.extend([source[lo:hi],np.zeros(round(rate*.35))])
        clips.append(np.zeros(round(rate*.5)))
    if not clips:
        raise ValueError("no changes")
    signal=np.concatenate(clips)
    if abs(signal).max()>=1:
        raise ValueError("clipping")
    with wave.open(path,'wb') as f:
        f.setparams((1,2,rate,0,'NONE','NONE'))
        f.writeframes(np.rint(signal*32767).astype('<i2').tobytes())

def main(path):
    raw=subprocess.check_output(['ffmpeg','-v','error','-i',path,'-ac','1','-ar','22050','-f','f32le','-'])
    x=np.frombuffer(raw,dtype='<f4').astype(float)
    data=inspect(x)
    print('duration, peak',len(x)/22050,abs(x).max())
    print('start, active seconds, rms dBFS, frication proxy ms, frication-aligned ratio dB, residual ms')

    print('median by position',np.median(data,axis=0).round(3))
    print('max within-triplet rms spread dB',np.ptp(data[:,:,2],axis=1).max())
    y=trial(x,data)
    after=inspect(y)
    assert np.array_equal(data[:,:,3],after[:,:,3])
    print('post-trial median residual ms',np.median(after[:,:,5],axis=0))
    print('changed samples',np.count_nonzero(x!=y))
    if len(sys.argv)>2:
        export_pairs(sys.argv[2],x,y,data)
if __name__=='__main__':
    main(sys.argv[1])
