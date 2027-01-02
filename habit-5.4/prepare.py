"""Rebuild PixelHabit 5.4 from the sibling apphub archive, without publishing signing material."""
from pathlib import Path
import hashlib, subprocess, tempfile, zipfile

here = Path(__file__).resolve().parent
source = here.parent / "habit.zip"
if hashlib.sha256(source.read_bytes()).hexdigest() != "33268f2615512e470cda5050debe47ae982e9822004ec73f84bceb8ad2965889":
    raise SystemExit("habit.zip changed. Review the patch before applying it to a new base.")
with tempfile.TemporaryDirectory() as tmp:
    root = Path(tmp)
    with zipfile.ZipFile(source, metadata_encoding='utf-8') as archive:
        for item in archive.infolist():
            if not item.filename.lower().endswith(('.keystore', '.jks')):
                archive.extract(item, root)
    subprocess.run(['git', 'apply', str(here / 'habit-5.4.patch')], cwd=root, check=True)
    target = Path.cwd() / 'PixelHabit-5.4-source.zip'
    with zipfile.ZipFile(target, 'x', zipfile.ZIP_DEFLATED) as release:
        for path in sorted(root.rglob('*')):
            if path.is_file():
                release.write(path, path.relative_to(root))
    print(target)
