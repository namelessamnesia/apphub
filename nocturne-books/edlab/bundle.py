import struct,shutil,os,hashlib
def bundle(out,files):
    with open(out,'wb') as f:
        f.write(b'NOCTED01')
        for item in files:
            f.write(struct.pack('>I',os.path.getsize(item)))
            with open(item,'rb') as data:
                shutil.copyfileobj(data,f)
    with open(out,'rb') as f:
        print(hashlib.file_digest(f,'sha256').hexdigest())
if __name__=='__main__':
    bundle('Nocturne-ED.ned',['ed.onnx','Nocturne-six.nvoice']+[f'slot{i}.bin' for i in range(6)])
