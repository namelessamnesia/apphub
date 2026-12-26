"""On the computer of the person who owns the voice profiles. No uploads or network calls."""
import argparse, getpass, json, pathlib, shutil, subprocess, tempfile, zipfile
from pathlib import Path
p=argparse.ArgumentParser(description="Personalize a Nocturne Books ARM64 build locally, keeping the same signer.")
for name in ('base','profile','keystore','out'):
    p.add_argument(name,type=Path)
args=p.parse_args()
home=Path(__file__).resolve().parent
if args.out.exists():raise ValueError('Use a new output filename.')
data=args.profile.read_bytes()
if len(data)>131072 or json.loads(data).get("format")!='nocturne.openvoice.v2.1':raise ValueError("Unknown profile")
passwords=getpass.getpass('Keystore password ')+'\n'+getpass.getpass('Key password ')+'\n'
with tempfile.TemporaryDirectory() as tmp:
    unsigned=Path(tmp)/'unsigned.apk'
    shutil.copyfile(args.base,unsigned)
    with zipfile.ZipFile(unsigned,'a') as z:
        if 'assets/family.nvoice' in z.namelist() or 'assets/silero/colour.onnx' not in z.namelist():
            raise ValueError("Choose a standard Nocturne build with OpenVoice support.")
        z.writestr('assets/family.nvoice',data,compress_type=zipfile.ZIP_DEFLATED)
    subprocess.run(['java','-cp',str(home/'apksig.jar'),str(home/'LocalSigner.java'),args.base,unsigned,
        args.keystore,args.out],check=True,text=True,input=passwords)
with zipfile.ZipFile(args.base) as a, zipfile.ZipFile(args.out) as b:
    assert not b.testzip() and b.read('assets/family.nvoice')==data
    assert set(b.namelist())==set(a.namelist())|{'assets/family.nvoice'}
    for name in a.namelist():
        u,v=a.getinfo(name),b.getinfo(name)
        assert (u.CRC,u.file_size)==(v.CRC,v.file_size)
        if name.endswith('.so'):assert u.header_offset==v.header_offset
print('APK checked. Keep it private. Anyone who has this APK can extract the voice profiles.')
