"""Prepare the four fixed Russian models for an offline personal build or emulator test."""
from pathlib import Path
import hashlib, shutil, subprocess, sys, tempfile, zipfile, tarfile

models={
    "irina":"b0000a509f7551a80742eed5c43b8eb03f469cb9f0a42f6feee96ce0da0ebab8",
    "denis":"d710e29eb7854c42461d16d65d3cef753cc559639ca75806edc75ba71f23af66",
    "dmitri":"7636793307f634ce54c6e65528a91a61683114f1a6635a08caf64ba6c54e6a63",
    "ruslan":"93b9f8c7b34c1420bdc253a0ce5ab1cb6b6be2e8fa26c1f3b36c6189233c3e7e"
}
def prepare(target, cache):
    target.mkdir(exist_ok=True,parents=True)
    for speaker,digest in models.items():
        stem=f"vits-piper-ru_RU-{speaker}-medium-int8"
        url=f"https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/{stem}.tar.bz2"
        archive=cache/(speaker+"-int8.tar.bz2")
        if not archive.exists():
            subprocess.run(["curl","-fsSL","--retry","3","--max-time","180",url,"-o",archive],check=True)
        if hashlib.sha256(archive.read_bytes()).hexdigest()!=digest:raise ValueError(speaker)
        with tarfile.open(archive) as tar:
            for entry,suffix in [(f"ru_RU-{speaker}-medium.onnx","onnx"),("tokens.txt","txt"),("MODEL_CARD","md")]:
                with tar.extractfile(stem+"/"+entry) as src, (target/f"{speaker}.{suffix}").open("wb") as dst:
                    shutil.copyfileobj(src,dst)
            if speaker=="irina":
                with zipfile.ZipFile(target/"phones.zip","w",zipfile.ZIP_DEFLATED,compresslevel=9) as z:
                    for item in tar:
                        if item.isfile() and item.name.startswith(stem+"/espeak-ng-data/"):
                            name=item.name[len(stem)+1:]
                            if ".." in Path(name).parts:raise ValueError(name)
                            z.writestr(name,tar.extractfile(item).read())
                assert "espeak-ng-data/ru_dict" in z.namelist()
        print("Piper",speaker,"verified",flush=True)
    (target/"SOURCE.txt").write_text("Piper ru_RU medium INT8 · rhasspy/piper-voices · k2-fsa/sherpa-onnx/releases/tag/tts-models\n"
        "eSpeak NG data · https://github.com/espeak-ng/espeak-ng · GPL-3.0-or-later\n"
        "https://www.gnu.org/licenses/gpl-3.0.html\n", encoding="utf-8")

if __name__=="__main__":
    with tempfile.TemporaryDirectory() as tmp:
        prepare(Path(sys.argv[1]),Path(sys.argv[2] if len(sys.argv)>2 else tmp))
