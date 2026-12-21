from mesh import *
from PIL import Image
with open('./tex','wb') as f:
 for i,name in [(0,'body'),(6,'face')]:
  acc(i+2).astype('f').tofile(f);np.array(Image.open('assets/blanche_'+name+'.jpg').convert('RGB').resize((2048,2048))).tofile(f)
import subprocess, sys
m=np.fromfile('m3','f').reshape(10,96,117,4,3)
m[list(range(10))+[4,8,3]].tofile('mov3')
subprocess.run(['g++','-O3','-fopenmp','final.cpp','-o','final3'],check=True)
subprocess.run([sys.executable,'movie3.py'],check=True)
