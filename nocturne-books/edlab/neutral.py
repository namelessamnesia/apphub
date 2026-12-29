"""Build an emulator-only fixture from stock speech. Never upload this fixture."""
from adaptive import torch,feats,json,np
from bundle import bundle
from scipy.io.wavfile import read
from pathlib import Path
import sys
folder=Path(sys.argv[1])
data=json.loads((folder.parent/'family.nvoice').read_text())
data['names']+=['Trial A','Trial B','Trial C']
data['vectors']+=data['bases']+[data['bases'][0]]
data['defaults']=[1,0,0,0,0,0]
Path('test.json').write_text(json.dumps(data))
for i,name in enumerate(['aidar','eugene']):
    rate,x=read(folder/(name+'.wav'))
    assert rate==24000
    y=feats(x[:rate*3].astype('f')/32768)
    bank=torch.cat((y,torch.ones(len(y),2)),1)
    params=torch.zeros(20,1024)
    params[:2]=torch.arange(1024)
    params[4:]=torch.eye(16).repeat(64,1).reshape(16,1024)
    with open(f'{i}.bin','wb') as f:
        params.numpy().tofile(f)
        bank.numpy().tofile(f)
bundle('fixture.bin',['ed.onnx','test.json']+['0.bin','1.bin']*3)
