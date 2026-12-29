"""Prepare checksum-pinned public Chatterbox model. Private source audio is never downloaded by CI."""
import argparse,hashlib,json,os,shutil,subprocess
from pathlib import Path
REV="452d3f434aa592098f1eedac9099f33642ab2da5"
BASE=f"https://huggingface.co/onnx-community/chatterbox-multilingual-ONNX/resolve/{REV}/"
FILES={
 "tokenizer.json":"29d48c4a178f6af3ad5130097c34744639e9294847b38a7b912c8c68027cb819",
 "onnx/language_model_q4.onnx":"7f8cdca83b2493536cbf3acf421199808a3d68736f55f4eabd20ef8a99da4313",
 "onnx/language_model_q4.onnx_data":"e79ab8784122a501718868b9631ff46e151c552d9b24e50f25d721f375e3526c",
 "onnx/embed_tokens.onnx":"f785819ca4f6271262d5bb8971d62796c3a909e3b031982c113dbe83a4c3b854",
 "onnx/embed_tokens.onnx_data":"2a15f7dd73b2ee47f6edf87740324011594b5a528ed6471ae55e327ed6cad68c",
 "onnx/conditional_decoder.onnx":"1656d0d31332bae1854839959a3139300ebb67c178651dfa3f8c5fbfa5351351",
 "onnx/conditional_decoder.onnx_data":"51d58345a272747665ec9d5bb61e01835258a940e321a288582ac4c18cf01b5a",
}
def digest(path):
 h=hashlib.sha256()
 with path.open("rb") as f:
  while buf:=f.read(1048576):h.update(buf)
 return h.hexdigest()
def fetch(cache,path,expected):
 out=cache/Path(path).name
 if out.is_file() and digest(out)==expected:return out
 tmp=out.with_suffix(out.suffix+".download")
 subprocess.run(["curl","-fsSL","--retry","3","--connect-timeout","20",BASE+path,"-o",str(tmp)],check=True)
 if digest(tmp)!=expected:raise RuntimeError("Model source digest mismatch "+path)
 tmp.replace(out);return out
def main():
 ap=argparse.ArgumentParser();ap.add_argument("assets",type=Path);ap.add_argument("profiles",type=Path);ap.add_argument("--cache",type=Path,required=True)
 args=ap.parse_args();cache=args.cache;cache.mkdir(parents=True,exist_ok=True);root=args.assets;root.mkdir(parents=True,exist_ok=True)
 for path,sha in FILES.items():fetch(cache,path,sha)
 ort_file=cache/"decoder.ort";ort_hash=cache/"decoder.ort.sha256"
 if not (ort_file.is_file() and ort_hash.is_file() and digest(ort_file)==ort_hash.read_text().strip()):
  from onnxruntime.quantization import quantize_dynamic,QuantType
  import onnxruntime as ort
  intermediate=cache/"decoder-int8.onnx"
  for f in [intermediate,cache/"decoder-int8.onnx.data",ort_file]:
   if f.exists():f.unlink()
  quantize_dynamic(str(cache/"conditional_decoder.onnx"),str(intermediate),op_types_to_quantize=["MatMul","Gemm"],weight_type=QuantType.QInt8,per_channel=True,reduce_range=False,use_external_data_format=True,extra_options={"MatMulConstBOnly":True})
  opts=ort.SessionOptions();opts.intra_op_num_threads=3;opts.inter_op_num_threads=1
  opts.graph_optimization_level=ort.GraphOptimizationLevel.ORT_ENABLE_EXTENDED
  opts.optimized_model_filepath=str(ort_file);opts.add_session_config_entry("session.save_model_format","ORT")
  session=ort.InferenceSession(str(intermediate),opts,providers=["CPUExecutionProvider"]);del session
  ort_hash.write_text(digest(ort_file)+"\n")
  intermediate.unlink();(cache/"decoder-int8.onnx.data").unlink()
 names=["tokenizer.json","language_model_q4.onnx","language_model_q4.onnx_data","embed_tokens.onnx","embed_tokens.onnx_data","decoder.ort"]
 for name in names:shutil.copyfile(cache/name,root/name)
 for i in range(6):
  name=f"slot{i}.bin";source=args.profiles/name
  assert source.is_file() and 16<source.stat().st_size<2_000_000
  shutil.copyfile(source,root/name);names.append(name)
 # These are the user-authorized six precomputed acoustic prompt tensors.
 # No original MP3, full reference recordings, or reference transcripts are in the package.
 manifest={"format":"nocturne.chatter.v1","fixture":False,"files":[{"name":n,"size":(root/n).stat().st_size,"sha256":digest(root/n)} for n in names]}
 (root/"manifest.json").write_text(json.dumps(manifest,separators=(",",":"))+"\n")
 print("Chatterbox assets",sum(f["size"] for f in manifest["files"]),"bytes",len(names),"files")
if __name__=="__main__":main()
