"""Run from any working directory. Generated files stay in out/."""
import argparse, gzip, shutil, subprocess, sys
from pathlib import Path
root = Path(__file__).resolve().parent
out = root / "out"
demo = out / "demo"
args = argparse.ArgumentParser()
args.add_argument("--rebuild", action="store_true")
args.add_argument("--cloth", action="store_true")
args.add_argument("--assets", type=Path, default=root.parent / "CourtVR/assets")
args.add_argument("--godot", default="godot")
opt = args.parse_args()
shutil.copytree(root / "demo", demo, dirs_exist_ok=True)
def python(script):
    subprocess.run([sys.executable, script + ".py"], cwd=out, check=True)
def godot(script):
    subprocess.run([opt.godot, "--headless", "-s", script + ".gd"], cwd=demo, check=True, timeout=90)
if opt.rebuild or opt.cloth:
    for file in (root / "pipeline").glob("*.*"):
        shutil.copy(file, out)
    for file in (root / "pipeline").glob("*.gz"):
        (out / file.stem).write_bytes(gzip.decompress(file.read_bytes()))
    (out / "assets").mkdir(exist_ok=True)
    for file in opt.assets.glob("blanche*"):
        if file.suffix in [".gltf", ".bin", ".jpg"]:
            shutil.copy(file, out / "assets")
    (out / "qa").mkdir(exist_ok=True)
    for step in ["build", "weights", "cap", "pilot", "export3"]:
        python(step)
    glb = out / "qa/Blanche.glb"
    print("Identical GLB:", glb.read_bytes() == (root / "Blanche.glb").read_bytes(), flush=True)
    shutil.copy(out / "qa/check.json", demo)
else:
    glb = root / "Blanche.glb"
shutil.copy(glb, demo)
godot("build")
(demo / glb.name).unlink()
godot("test")
godot("verify")
if opt.rebuild or opt.cloth:
    shutil.copy(demo / "check3", out)
    python("qa3")
    if opt.cloth:
        python("cloth")
print("Open", demo / "project.godot")
