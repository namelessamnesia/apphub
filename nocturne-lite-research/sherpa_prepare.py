import argparse,json,onnx,pathlib
p=argparse.ArgumentParser();p.add_argument('onnx');p.add_argument('config');p.add_argument('tokens');a=p.parse_args()
cfg=json.load(open(a.config));m=onnx.load(a.onnx)
metadata={'model_type':'vits','comment':'piper','language':'Russian','voice':cfg['espeak']['voice'],'has_espeak':1,'n_speakers':cfg['num_speakers'],'sample_rate':cfg['audio']['sample_rate']}
del m.metadata_props[:]
for k,v in metadata.items():
 x=m.metadata_props.add();x.key=k;x.value=str(v)
onnx.checker.check_model(m);onnx.save(m,a.onnx)
with open(a.tokens,'w',encoding='utf-8') as f:
 for s,ids in cfg['phoneme_id_map'].items():
  if len(s)!=1 or s in ['\n','\r']:continue
  if len(ids)!=1:raise RuntimeError('Non-single token mapping: '+repr(s))
  f.write(f'{s} {ids[0]}\n')
print('metadata and tokens ready')
