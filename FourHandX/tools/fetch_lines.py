"""Build-time only. Bundle the pinned Russian CTC recognizer and its notices."""
from pathlib import Path
import hashlib
import urllib.request

REV = '4c81739cc05ca5e0c03e5718d97030b2c450759e'
ROOT = 'https://huggingface.co/metrika-labs/PP-OCRv6_tiny_rec_cyrillic_onnx/resolve/'+REV+'/'
dest = Path('app/src/main/assets/lines')
dest.mkdir(parents=True,exist_ok=True)
CHECKS = {
    'LICENSE': '7cee4a0f79107556a3e2db609b15655d07925497ecea3b66c21f43b58ef1616e',
    'NOTICE': '5a4a4b6c9e20d1a1be7e3a8ae6d0de82e7bbdd983d3c49404fc70c7b0e2e97e5',
    'inference.onnx': 'd771f6c56dcab919552b7e2e86aa502a8aec465d186cb72a47022afd8a829559',
    'inference.yml': 'eba45b9eb2de5ebd81524208742aa2dd680e70db4d4bb491d94416affad3e444',
}

for name, expected in CHECKS.items():
    target = dest/name
    if target.is_file():
        data = target.read_bytes()
    else:
        with urllib.request.urlopen(ROOT+name, timeout=40) as stream:
            data = stream.read(4000001)
    digest = hashlib.sha256(data).hexdigest()
    if digest != expected:
        raise ValueError(f'Wrong checksum for {name}: {digest}')
    if not target.exists():
        target.write_bytes(data)
    print(name,len(data),digest)
