"""Build-time only. Bundle the pinned Russian CTC recognizer and its notices."""
from pathlib import Path
import hashlib
import urllib.request
import time

REV = '4c81739cc05ca5e0c03e5718d97030b2c450759e'
ROOT = 'https://huggingface.co/metrika-labs/PP-OCRv6_tiny_rec_cyrillic_onnx/resolve/'+REV+'/'
dest = Path('app/src/main/assets/lines')
dest.mkdir(parents=True,exist_ok=True)
for name in ('LICENSE','NOTICE','inference.yml','inference.onnx'):
    for retry in range(3):
        try:
            with urllib.request.urlopen(ROOT+name, timeout=40) as stream:
                data = stream.read(4000001)
            assert 50 < len(data) < 4000000
            break
        except OSError as err:
            if retry == 2: raise
            print(err)
            time.sleep(3)
    digest = hashlib.sha256(data).hexdigest()
    print(name, len(data), digest)
    (dest/name).write_bytes(data)
