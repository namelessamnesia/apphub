"""ASR screen for omissions only. No reference text or prompt given to the model."""
import sys, subprocess, numpy as np
from pathlib import Path
from faster_whisper import WhisperModel

asr=WhisperModel(sys.argv[1],device="cpu",compute_type="int8",cpu_threads=2)
for file in sorted(map(Path,sys.argv[2:])):
    raw=subprocess.check_output(["ffmpeg","-v","error","-i",str(file),"-ar","16000","-ac","1","-f","f32le","-"])
    parts,info=asr.transcribe(np.frombuffer(raw,dtype="<f4").copy(),language="ru",beam_size=3,condition_on_previous_text=False)
    print(file.name," ".join(part.text.strip() for part in parts),sep="\t",flush=True)
