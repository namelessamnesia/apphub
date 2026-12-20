"""Regenerate the deformation masks of the specific Court VR Blanche mesh.

Run with Python 3 and NumPy, then run blanche_hands.py to restore digit masks. Positions are in rest-space metres. No source
texture, vertex, skeleton, weight or topology is rewritten.
"""
import json
from pathlib import Path
import numpy as np

folder = Path(__file__).resolve().parent.parent / "assets"
path = folder / "blanche.gltf"
doc = json.loads(path.read_text())
prim = doc['meshes'][0]['primitives'][0]
attrs = prim['attributes']
filename = 'blanche_flex.bin'
if attrs.get('COLOR_0') is not None:
    assert doc['buffers'][-1]['uri'] == filename
    assert attrs.pop('COLOR_0') == len(doc['accessors']) - 2
    assert attrs.pop('TEXCOORD_1') == len(doc['accessors']) - 1
    del doc['accessors'][-2:], doc['bufferViews'][-2:], doc['buffers'][-1:]

def array(name, dtype, width):
    accessor = doc['accessors'][attrs[name]]
    v = doc['bufferViews'][accessor['bufferView']]
    return np.fromfile(folder / doc['buffers'][v['buffer']]['uri'], dtype,
                       accessor['count'] * width, offset=v['byteOffset']).reshape(-1, width)

def smooth(a,b,x):
    u = np.clip((x-a)/(b-a), 0, 1)
    return u*u*(3-2*u)

def bell(a,b,c,d,y):
    return smooth(a,b,y)*(1-smooth(c,d,y))

x,y,z = array('POSITION','<f4',3).T
assert len(x) == 46753
joints = array('JOINTS_0','u1',4)
weights = array('WEIGHTS_0','u1',4)/255.
def group(*indices):
    return (np.isin(joints,indices)*weights).sum(axis=1)

# Muscle bellies taper to zero before joints, shoes and the skirt seam.
quads = group(7,15)*bell(.553,.63,.697,.79,y)*(.34+.66*smooth(-.04,.064,z))
# Use rest coordinates, so the two lobes rotate with the shin. The inner
# head extends farther down. Leave the Achilles and knee unmodified.
shin_axis = .117 - .054*(y-.36)
lateral = np.abs(x)-shin_axis
rear = smooth(.005,-.071,z)
inner = np.exp(-((lateral+.023)/.028)**2-((y-.341)/.078)**2)
outer = np.exp(-((lateral-.025)/.027)**2-((y-.377)/.064)**2)
calves = group(8,16)*bell(.215,.286,.419,.485,y)*rear
calves *= np.minimum(1.,.16+.85*inner+.75*outer)
assert not np.any(calves[(y<=.215)|(y>=.485)])
arms = group(12,20)*bell(1.116,1.17,1.26,1.335,y)
breath = group(1,2)*bell(.988,1.095,1.264,1.39,y)*smooth(-.055,.06,z)
hem = group(0,7,15)*bell(.763,.797,.824,.968,y)
side = smooth(-.025,.025,x)
# The generated sweatshirt has a spurious mirrored badge on its right.
patch = bell(-.138,-.113,-.047,-.022,x)*bell(1.29,1.316,1.376,1.401,y)*smooth(.018,.047,z)
hem = .5 + .5*(hem-patch)
# Alpha is free below the waist. Encode the hamstrings on thigh vertices
# and the broad rear panel on the skirt without changing guide coordinates.
back_thigh = bell(.56,.626,.721,.763,y)*smooth(.002,-.065,z)
back_thigh *= np.minimum(1.,quads*4)
seat = bell(.798,.864,.901,.959,y)*smooth(-.039,-.132,z)
seat *= np.exp(-((np.abs(x)-.085)/.093)**2)*group(0,7,15)
seat *= np.minimum(1.,np.maximum(0.,2*hem-1)*6)
assert not np.any((seat>0)&(back_thigh>0))
assert not np.any((seat+back_thigh>0)&(breath>0))
# Check the actual 8-bit packing, not just the float fields.
assert np.all(np.rint(quads[back_thigh*255>.5]*255)>0)
assert np.all(hem[seat*255>.5]>.50025)
for mask in (seat,back_thigh,calves):
    assert all(mask[x*sign>0].max()>.65 for sign in (-1,1))
fields = [quads,calves,arms,breath+back_thigh+seat,np.maximum(2*hem-1,0)]
assert all(np.isfinite(f).all() and f.max()>.55 and f.min()>=0 for f in fields)
# Hem vertices use the two inactive calf/sleeve channels as rest coordinates.
skirt = np.rint(hem*65535)>32768
fields[1]=np.where(skirt,(.98-y)/.20,fields[1])
fields[2]=np.where(skirt,.5+np.arctan2(x,z+.016)/(2*np.pi),fields[2])
data = bytearray()
for name,values,fmt,typ,num in [
    ('COLOR_0',fields[:4],'u1','VEC4',5121),
    ('TEXCOORD_1',[side,hem],'<u2','VEC2',5123)]:
    raw = np.rint(np.clip(np.stack(values,axis=1),0,1)*np.iinfo(fmt).max).astype(fmt).tobytes()
    attrs[name] = len(doc['accessors'])
    doc['accessors'].append(dict(bufferView=len(doc['bufferViews']), componentType=num,
                                 count=len(x),type=typ,normalized=True))
    doc['bufferViews'].append(dict(buffer=len(doc['buffers']),byteOffset=len(data),
                                   byteLength=len(raw),target=34962))
    data.extend(raw)
doc['buffers'].append(dict(uri=filename,byteLength=len(data)))
(folder/filename).write_bytes(data)
path.write_text(json.dumps(doc,separators=(',',':')))
print('Quads, calves, arms, breath, rear thighs, seat > 0.1:', [int((m>.1).sum()) for m in (quads,calves,arms,breath,back_thigh,seat)])
