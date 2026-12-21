from PIL import Image,ImageDraw,ImageFont
import numpy as np,subprocess as sp
from pathlib import Path
from mesh import acc
with open("tex","wb") as f:
 for i,name in [(0,"body"),(6,"face")]:
  acc(i+2).astype("f").tofile(f)
  np.array(Image.open("assets/blanche_"+name+".jpg").convert("RGB").resize((2048,2048))).tofile(f)
for key in ["view","close"]:
 src=Path("final.cpp").read_text().splitlines()
 idx=next(i for i,line in enumerate(src) if "float scale=w/" in line)
 src[idx]=("g={view?0.18f:0.f,1.28f,1.5f};" if key=="view" else "V focus=film[u].m[38].t;g={view?focus.z:focus.x,focus.y,.33f};")+"float scale=w/g.z;"
 Path(key+".cpp").write_text("\n".join(src))
 sp.run(["g++","-O3","-fopenmp",key+".cpp","-o",key],check=True)
m=np.fromfile('gestures.bin','f').reshape(4,108,117,4,3)
m[[0,2],20:92].tofile('detail.bin')
font=lambda n:ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf',n)
out=sp.Popen('ffmpeg -y -loglevel error -f rawvideo -pix_fmt rgb24 -s 1280x728 -r 36 -i - -c:v libx264 -threads 4 -preset fast -crf 15 -pix_fmt yuv420p -movflags +faststart Blanche-Gestures.mp4'.split(),stdin=sp.PIPE)
titles=['Приветствие  /  правая рука','Приветствие  /  левая рука','Указание  /  правая рука','Указание  /  левая рука','Пальцы  /  приветствие','Пальцы  /  указание']
for stage,(exe,src,n) in enumerate([('view','gestures.bin',108),('close','detail.bin',72)]):
 raw=sp.Popen(['./'+exe,src,'640','2',str(n)],stdout=sp.PIPE)
 for i in range(4 if not stage else 2):
  k=i+stage*4
  im=Image.new('RGB',(1280,728),'#111b25');d=ImageDraw.Draw(im)
  d.text((24,14),titles[k],font=font(27),fill='white')
  d.text((1255,16),'БЛАНШ    /    0%d     •     %s'%(k+1,'× 0,5' if stage else '× 1'),font=font(22),fill='#75e3c8',anchor='ra')
  for x,t in [(25,'Спереди'),(665,'В профиль')]:d.text((x,54),t,font=font(18),fill='#c4d5e2')
  for j in range(n):
   im.paste(Image.frombytes('RGB',(1280,640),raw.stdout.read(1280*640*3)),(0,88))
   d.rectangle((639,88,641,727),fill='#111b25')
   d.rectangle((0,84,int((j+1)*1280/n),86),fill='#75e3c8')
   out.stdin.write(im.tobytes()*(stage+1))
 assert raw.wait()==0
out.stdin.close();assert out.wait()==0
