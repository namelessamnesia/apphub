"""Strip clips and reuse Court textures. Run with Python 3, no dependencies."""
import json,struct,sys
from pathlib import Path
base=Path(__file__).resolve().parent
assets=Path(sys.argv[1]) if len(sys.argv)>1 else base.parent/'CourtVR/assets'
raw=(base/'Blanche.glb').read_bytes()
n=struct.unpack_from('<I',raw,12)[0]
doc=json.loads(raw[20:20+n])
data=raw[28+n:]
source=json.loads((assets/'blanche.gltf').read_text())
doc['images']=source['images']
stop=doc.pop('animations')[0]['samplers'][0]['input']
doc['accessors']=doc['accessors'][:stop]
buf=bytearray()
views=[]
for a in doc['accessors']:
    v=doc['bufferViews'][a['bufferView']].copy()
    off=v.get('byteOffset',0)
    v['byteOffset']=len(buf)
    buf.extend(data[off:off+v['byteLength']])
    buf.extend(b'\0'*(-len(buf)%4))
    a['bufferView']=len(views)
    views.append(v)
doc['bufferViews']=views
doc['buffers']=[dict(uri='blanche_v3.bin',byteLength=len(buf))]
# Interpolate the sports liner hem between vertices instead of colouring
# entire triangles at the cut. Match the base skin at the lower edge.
liner=doc['meshes'][0]['primitives'][1]
a=doc['accessors'][liner['attributes']['POSITION']]
start=views[a['bufferView']]['byteOffset']
colors=bytearray()
for i in range(a['count']):
    x,y,z=struct.unpack_from('<fff',buf,start+12*i)
    w=max(0.,min(1.,(y-.663)/.008))
    w=w*w*(3-2*w)
    rgb=[int(round(255*((c+(d-c)*w)/255)**2.2)) for c,d in zip([158,113,87],[218,221,223])]
    colors.extend([*rgb,255])
liner['attributes']['COLOR_0']=len(doc['accessors'])
doc['accessors'].append(dict(bufferView=len(views),componentType=5121,normalized=True,count=a['count'],type='VEC4'))
views.append(dict(buffer=0,byteOffset=len(buf),byteLength=len(colors)))
buf.extend(colors)
doc['materials'][liner['material']]['pbrMetallicRoughness']['baseColorFactor']=[1.,1.,1.,1.]
doc['buffers'][0]['byteLength']=len(buf)
(assets/'blanche_v3.bin').write_bytes(buf)
(assets/'blanche_v3.gltf').write_text(json.dumps(doc,separators=(',',':')))
