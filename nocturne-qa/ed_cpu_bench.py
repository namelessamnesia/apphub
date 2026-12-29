"""CPU triage for exact 178 ED graph; no voice assets or audio outputs committed."""
import argparse, gc, json, os, subprocess, time
from pathlib import Path
import numpy as np
import onnx, onnxruntime as ort
from onnxruntime.quantization import quantize_dynamic, QuantType
from scipy.io import wavfile
from scipy.signal import resample_poly
p=argparse.ArgumentParser();p.add_argument("asset_dir",type=Path);p.add_argument("work",type=Path);a=p.parse_args()
a.work.mkdir(exist_ok=True,parents=True)
model=a.asset_dir/"ed.onnx"
raw=(a.asset_dir/"slot0").read_bytes()
params=np.frombuffer(raw[:81920],dtype="<f4").reshape(20,1024).copy()
bank=np.frombuffer(raw[81920:],dtype="<f4").reshape(-1,1026).copy()
# Unrelated neutral synthetic input only; no raw narrator material.
texts=["Где твой плащ?", "За окном стих дождь. Он открыл дверь и тихо позвал меня."]
signals=[]
for i,t in enumerate(texts):
    path=a.work/f"neutral{i}.wav"
    subprocess.run(["espeak-ng","-v","ru","-s","145","-w",str(path),t],check=True,stdout=subprocess.DEVNULL)
    rate,data=wavfile.read(path);x=resample_poly(data.astype(np.float32)/32768,16000,rate)
    # Same 60 ms guard as EdVoices.infer input.
    signals.append(np.pad(x,(0,960)).astype(np.float32))
print("model bytes",model.stat().st_size,"bank rows",len(bank),"inputs",[len(x) for x in signals],flush=True)
base={}
records=[]
def run(name,path,level,threads):
    t=time.perf_counter()
    op=ort.SessionOptions();op.graph_optimization_level=level;op.intra_op_num_threads=threads;op.inter_op_num_threads=1
    op.enable_cpu_mem_arena=False;op.enable_mem_pattern=False
    s=ort.InferenceSession(str(path),op,providers=["CPUExecutionProvider"])
    init=time.perf_counter()-t
    keys={i.name for i in s.get_inputs()}
    for k,x in enumerate(signals):
        feed={"audio":x,"bank":bank,"params":params}
        if "weight" in keys:feed["weight"]=np.asarray(.42,dtype=np.float32)
        # one warmup and two timed runs, compare raw converter outputs on identical input.
        y=s.run(None,feed)[0].reshape(-1);times=[]
        for _ in range(2):
            now=time.perf_counter();y=s.run(None,feed)[0].reshape(-1);times.append(time.perf_counter()-now)
        assert len(y)>0 and np.isfinite(y).all() and np.abs(y).max()>1e-5
        if name=="basic3":base[k]=y.copy()
        b=base[k]
        if len(b)==len(y):
            cos=float(np.dot(b,y)/(np.linalg.norm(b)*np.linalg.norm(y)+1e-12))
            rel=float(np.linalg.norm(b-y)/(np.linalg.norm(b)+1e-12))
        else:cos=rel=None
        row={"name":name,"threads":threads,"sample":k,"init":round(init,3),"seconds":round(float(np.median(times)),3),"audio_seconds":round((len(x)-960)/16000,3),"cos":cos,"relative_error":rel,"output_length":len(y)}
        records.append(row);print(json.dumps(row),flush=True)
    del s;gc.collect()
    (a.work/"results.json").write_text(json.dumps(records,indent=2))
L=ort.GraphOptimizationLevel
run("basic3",model,L.ORT_ENABLE_BASIC,3)
for n,l,th in [("basic2",L.ORT_ENABLE_BASIC,2),("extended2",L.ORT_ENABLE_EXTENDED,2),("all2",L.ORT_ENABLE_ALL,2),("all3",L.ORT_ENABLE_ALL,3)]:
    try:run(n,model,l,th)
    except Exception as e:print("candidate failed",n,repr(e),flush=True)
quant=a.work/"ed-q8.onnx"
try:
    quantize_dynamic(str(model),str(quant),op_types_to_quantize=["MatMul","Gemm"],weight_type=QuantType.QInt8,per_channel=True,reduce_range=False,extra_options={"MatMulConstBOnly":True},use_external_data_format=True)
    print("q8 bytes",sum(v.stat().st_size for v in a.work.glob("ed-q8.onnx*")),flush=True)
    run("q8basic2",quant,L.ORT_ENABLE_BASIC,2)
    run("q8all2",quant,L.ORT_ENABLE_ALL,2)
except Exception as e:print("quant candidate failed",repr(e),flush=True)
