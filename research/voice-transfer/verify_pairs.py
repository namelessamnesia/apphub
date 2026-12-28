import numpy as np
import wave
import tail_probe as tp
def check(path, wav):
    raw=tp.subprocess.check_output(['ffmpeg','-v','error','-i',path,'-ac','1','-ar','22050','-f','f32le','-'])
    x=np.frombuffer(raw,dtype='<f4').astype(float)
    data=tp.inspect(x)
    y=tp.trial(x,data)
    after=tp.inspect(y)
    assert np.array_equal(data[:,:,3],after[:,:,3])
    with wave.open(wav,'rb') as f:
        assert f.getframerate()==22050 and f.getsampwidth()==2 and f.getnchannels()==1
        pairs=np.frombuffer(f.readframes(f.getnframes()),dtype='<i2')
    k=0
    count=0
    for i,row in enumerate(data.reshape(-1,6)):
        t,d,_,_,_,res=row
        a=round((t-.04)*22050)
        b=round((t+d+.12)*22050)
        if np.array_equal(x[a:b],y[a:b]): continue
        assert i%3!=0
        assert res>=90
        guard=round((t+d)*22050)-round(res*22.05)+1320
        assert np.array_equal(x[a:guard],y[a:guard])
        for src in (x,y):
            assert np.array_equal(np.rint(src[a:b]*32767).astype('<i2'),pairs[k:k+b-a])
            k+=b-a+round(.35*22050)
        k+=11025
        count+=1
    assert k==len(pairs)
    print(count,'matched pairs')
if __name__=='__main__':
    import sys
    check(*sys.argv[1:])
