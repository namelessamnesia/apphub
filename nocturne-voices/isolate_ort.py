"""Give the official Android ORT Java bindings a private, matching runtime.

Sherpa's own libonnxruntime.so does not export the C API needed by the Java JNI.
Only replace the two ELF dynamic strings (SONAME and NEEDED). Equal-length names
keep the segment offsets, alignment and relocations intact.
"""
from pathlib import Path
import sys
from zipfile import ZipFile

aar = Path(sys.argv[1])
old, new = b"libonnxruntime.so", b"libnocturneort.so"
assert len(old) == len(new)
abis = set()
with ZipFile(aar) as src, ZipFile(aar.with_suffix(".tmp"), "w") as dst:
    for info in src.infolist():
        data = src.read(info)
        if info.filename.startswith("jni/") and info.filename.endswith(("/libonnxruntime.so", "/libonnxruntime4j_jni.so")):
            _, abi, file = info.filename.split("/")
            abis.add((abi, file))
            if old + b"\0" not in data:
                raise ValueError("Expected the ORT runtime dependency in " + info.filename)
            data = data.replace(old + b"\0", new + b"\0")
            info.filename = info.filename.replace(old.decode(), new.decode())
        dst.writestr(info, data)
for abi in ("arm64-v8a", "x86_64"):
    for file in ("libonnxruntime.so", "libonnxruntime4j_jni.so"):
        assert (abi, file) in abis
aar.with_suffix(".tmp").replace(aar)
