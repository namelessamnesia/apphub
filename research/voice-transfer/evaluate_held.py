"""Evaluate held-out neutral phrases from one source waveform per speaker.
Logs aggregate measurements only; private references and rendered audio stay local."""
from measure import *
from collections import defaultdict
stats=defaultdict(list)
for slot,actor in enumerate(pack['defaults']):
    clips=defaultdict(list)
    for n in range(3,6):
        q=np.load(f'signal{actor}{n}.npz')
        x=q['x']; expected=words(str(q['s']))
        files=dict(A=f'base{actor}{n}{slot}',B=f'knn{slot}{n}',D=f'adapt{slot}{n}',E=f'map{slot}{n}')
        for k in ['S']+list(files):
            z=x if k=='S' else np.load(files[k]+'.npy')
            if k!='S': clips[k].append(z)
            guessed=words(rec(z))
            a,b=compare(x,z)
            row=[a,b,tail(x,z),dist(expected,guessed),len(expected),int(guessed[-1:]!=expected[-1:]),abs(len(z)-len(x))*1000/22050]
            stats[k].append(row)
            print('row',slot,n,k,*row,flush=True)
    for k in clips:
        scores=anchors@speaker(np.concatenate(clips[k]))
        print('cam',slot,k,scores.argmax(),round(scores[slot],4),flush=True)
for k,a in stats.items():
    a=np.asarray(a)
    print('overall',k,'median_pitch_vuv_tail',np.median(a[:,:3],axis=0).tolist(),'word_edits',int(a[:,3].sum()),'words',int(a[:,4].sum()),'last_word_errors',int(a[:,5].sum()),'median_drift_ms',float(np.median(a[:,6])),flush=True)
