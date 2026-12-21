from pilot import clips
from PIL import Image,ImageDraw,ImageFont
import subprocess as sp
w=768
def font(s,b=False):return ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans'+('-Bold' if b else '')+'.ttf',s)
out=sp.Popen('ffmpeg -loglevel error -y -f rawvideo -pix_fmt rgb24 -s 1536x1680 -r 24 -i - -c:v libx264 -threads 5 -preset veryfast -crf 16 -pix_fmt yuv420p -movflags +faststart Blanche-V3.mp4'.split(),stdin=sp.PIPE)
raw=sp.Popen('./final3 ./mov3 768 4 96'.split(),stdout=sp.PIPE)
for i,(_,k,start,end,title) in enumerate(clips+[('',24,0,0,'Пальцы правой руки'),('',6,0,0,'Юбка при приседании'),('',20,0,0,'Волосы при повороте')]):
 im=Image.new('RGB',(1536,1680),'#101923');d=ImageDraw.Draw(im)
 d.text((30,17),f'{i+1:02d} / 13',font=font(31,True),fill='#75e3c8')
 d.text((208,13),title,font=font(36,True),fill='white')
 d.text((1506,36),'БЛАНШ   03   /     CMU  14_%02d'%k,font=font(23),anchor='rm',fill='#c3d0df')
 for x,y,t in [(0,70,'Спереди'),(768,70,'Слева'),(0,876,'Со спины'),(768,876,'Справа')]:
  d.text((x+22,y+2),t,font=font(21),fill='#d2dee8')
 for j in range(96):
  fr=Image.frombytes('RGB',(1536,1536),raw.stdout.read(1536**2*3))
  for y in [0,768]:im.paste(fr.crop((0,y,1536,y+768)),(0,106+y+(38 if y else 0)))
  d.rectangle((766,106,769,1679),fill='#101923')
  d.rectangle((0,65,(j+1)*16-1,67),fill='#75e3c8')
  out.stdin.write(im.tobytes())
 print(i,flush=True)
out.stdin.close();assert out.wait()==raw.wait()==0
