"""Check that Sherpa is self-contained and OpenVoice JNI has its own runtime."""
from pathlib import Path
import sys
from zipfile import ZipFile

root=Path(sys.argv[1]).parent
with ZipFile(root/"sherpa-onnx-1.13.8.aar") as sherpa, ZipFile(root/"ort-java.aar") as ort:
    assert not set(x for x in sherpa.namelist() if x.endswith(".so")).intersection(ort.namelist())
    for abi in ("arm64-v8a","armeabi-v7a","x86_64"):
        folder="jni/"+abi+"/"
        runtime=folder+"libonnxruntime.so"
        assert runtime not in sherpa.namelist()
        assert b"libonnxruntime.so\0" not in sherpa.read(folder+"libsherpa-onnx-jni.so")
        assert b"OrtGetApiBase\0" in ort.read(runtime)
        assert b"libonnxruntime.so\0" in ort.read(folder+"libonnxruntime4j_jni.so")
        print(abi,"Sherpa embedded runtime, Microsoft ORT JNI pair present")
