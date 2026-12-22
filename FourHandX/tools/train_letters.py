"""Run from FourHandX with OPENBLAS_NUM_THREADS=3 and a local CoMNIST Cyrillic.zip.
See docs/NETWORK.md for attribution and holdout protocol. No network needed.
"""
import gzip
import hashlib
import io
import struct
import sys
import zipfile
import zlib
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont
from sklearn.neural_network import MLPClassifier

ABC = 'АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ'
ASSETS = Path('app/src/main/assets')
rng = np.random.default_rng(71)


def render():
    lines = {}
    for row in (ASSETS/'glyphs/ru.txt').read_text().splitlines():
        if row.startswith('G '):
            name = row.split()[1][-1]
            lines[name] = []
        if row.startswith(('L ', 'S ')):
            lines[name].append(np.array([[float(t) for t in pt.split(',')] for pt in row[2:].split()]))
    for ch, strokes in lines.items():
        for tilt in np.arange(0, .66, .10):
            for width in (4, 8, 12):
                canvas = Image.new('L', (512, 512))
                pen = ImageDraw.Draw(canvas)
                for line in strokes:
                    pts = [(round(110+2*x+(100-y)*2*tilt), round(50+2*y)) for x, y in line]
                    pen.line(pts, 255, width=width, joint='curve')
                    for x, y in [pts[0],pts[-1]]:
                        pen.ellipse((x-width//2, y-width//2, x+width//2, y+width//2),255)
                yield ch.upper(), canvas
    for name in ('marck', 'badscript', 'caveat'):
        font = ImageFont.truetype(str(ASSETS/'fonts'/(name+'.ttf')), 190)
        for ch in ABC+ABC.lower():
            for width in (0, 2):
                canvas = Image.new('L', (512,512))
                ImageDraw.Draw(canvas).text((50,50), ch, font=font, fill=255, stroke_width=width)
                yield ch.upper(),canvas


def prepare(im):
    if im.getbbox() is None: return
    im = im.crop(im.getbbox())
    if min(im.size)<5: return
    return im.resize(tuple(round(s*80/max(im.size)) or 1 for s in im.size), Image.Resampling.BOX)


def sample(im, aug=False):
    if aug:
        a,b,c,d = rng.normal([1,0,0,1], [.085,.18,.07,.07])
        im = im.transform((128,128),Image.Transform.AFFINE,
            (a,b,im.width/2-64*(a+b),c,d,im.height/2-64*(c+d)), Image.Resampling.BILINEAR)
        im = im.crop(im.getbbox())
    size = tuple(round(16+12*s/max(im.size)) for s in im.size)
    canvas = Image.new('L',(32,32))
    canvas.paste(im.resize(size, Image.Resampling.BOX),tuple((32-s)//2 for s in size))
    return np.asarray(canvas)


def features(images):
    x = np.array(images, dtype=np.float32) / 255
    x = (x + np.roll(x,1,1) + np.roll(x,1,2) + np.roll(np.roll(x,1,1),1,2))*.25
    dx = np.roll(x,-1,2)-np.roll(x,1,2)
    dy = np.roll(x,-1,1)-np.roll(x,1,1)
    a = np.arctan2(dy,dx)*np.float32(8/np.pi) % 8
    norm = np.hypot(dx,dy)
    hist = []
    for k in range(8):
        dist = abs(a-k)
        v = norm * np.maximum(0, 1-np.minimum(dist,8-dist))
        # 8x8 overlapping cells with step 4
        v = v.reshape(-1,8,4,8,4).sum(axis=(2,4))
        hist.append(v[:,1:,1:]+v[:,1:,:-1]+v[:,:-1,1:]+v[:,:-1,:-1])
    h = np.stack(hist,axis=3)
    h /= np.sqrt((h*h).sum(axis=3,keepdims=True)+1)
    return np.column_stack((h.reshape(len(h),-1),x.reshape(-1,8,4,8,4).mean(axis=(2,4)).reshape(len(h),-1)))


def train(path):
    train, test, seen = [], [], set()
    with zipfile.ZipFile(path) as z:
        for name in sorted(z.namelist()):
            if not name.endswith('.png'): continue
            label = name.split('/')[-2]
            if label not in ABC: continue
            im = Image.open(io.BytesIO(z.read(name))).getchannel('A')
            key = hashlib.sha256(im.tobytes()).digest()
            if key in seen: continue
            seen.add(key)
            small = prepare(im)
            if small is not None:
                (test if key[0]<40 else train).append((small,ABC.index(label)))
    print('unique real train/test', len(train),len(test),flush=True)
    if '--fixtures' in sys.argv:
        # Store thresholded crops only in the JVM test source set. Feed them
        # through the shipping Kotlin resize, HOG, int8 weights and confidence gate.
        dest = Path('app/src/test/resources/CoMNIST-holdout.bits.gz')
        dest.parent.mkdir(exist_ok=True)
        buf = bytearray()
        for im,label in test:
            buf.extend([label,im.width,im.height])
            buf.extend(np.packbits(np.asarray(im)>=96).tobytes())
        dest.write_bytes(gzip.compress(bytes(buf),mtime=0))
        return
    train.extend((prepare(im),ABC.index(ch)) for ch,im in render())
    def matrix(pairs,augment):
        imgs = [sample(im,augment) for im,_ in pairs]
        return np.vstack([features(imgs[i:i+512]) for i in range(0,len(imgs),512)])
    x = np.vstack([matrix(train,i>0) for i in range(6)])
    y = np.tile([l for _,l in train],6)
    print('training',x.shape,flush=True)
    net = MLPClassifier((192,96),batch_size=256,random_state=71, max_iter=45,
        learning_rate_init=.0015,early_stopping=True,n_iter_no_change=5,verbose=True)
    net.fit(x,y)
    # Symmetric int8 per output neuron. Measure the exact exported parameters.
    buf = bytearray(b'FH21')
    for w,b in zip(net.coefs_,net.intercepts_):
        scale = abs(w).max(axis=0)/127
        q = np.rint(w/scale).astype('int8')
        w[:] = q*scale
        for j in range(len(b)):
            buf.extend(struct.pack('>ff',b[j],scale[j]))
            buf.extend(q[:,j].tobytes())
    buf.extend(struct.pack('>I',zlib.crc32(buf)))
    (ASSETS/'letters.fhn').write_bytes(buf)
    logits = np.log(net.predict_proba(matrix(test,False)).clip(1e-30))/1.7
    p = np.exp(logits)
    p /= p.sum(axis=1,keepdims=True)
    truth = np.array([l for _,l in test])
    hit = p.argmax(axis=1)==truth
    strong = (p.max(axis=1)>=.8) & ((p.max(axis=1)-np.sort(p,axis=1)[:,-2])>=.55)
    print('held out',len(hit),'correct',hit.sum(),'strong',strong.sum(),'strong correct',hit[strong].sum())
    print('sha256',hashlib.sha256(buf).hexdigest(),len(buf))


if __name__ == '__main__':
    train(sys.argv[1])
