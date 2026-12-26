from PIL import Image, ImageDraw
import numpy as np
from pathlib import Path
import os
os.chdir(Path(__file__).parent)
sheet=Image.new('RGB',(600,332),'#3c4048')
for i,name in enumerate(['art','banner_win','banner_lose']):
 im=Image.open(f'obsidian_raw{i}.png').convert('RGB')
 a=np.array(im.resize((258,92) if i else (148,132),0)).astype(float)
 r,g,b=a.transpose(2,0,1)
 dark=(r<100)&(g<68)&(b<118)
 a[dark]=a[dark]*[.81,.93,.79]+[5,5,6]
 if i==2:
  y,x=np.indices(a.shape[:2])
  cold=(b>g*1.3)&(b>r*.9)&(x>1)&(y>14)&(y<64)
  a[cold]=a[cold]*[.75,.83,.82]
 if i:
  x=np.arange(258)
  a=[16,13,23]+(a-[16,13,23])*np.interp(x,[0,9,22,36],[0,.16,.78,1])[None,:,None]
 m=Image.fromarray(a.astype('uint8')).quantize(44 if i else 36,method=0,kmeans=3,dither=0).convert('RGB')
 d=ImageDraw.Draw(m)
 ink='#130d1c'
 if i==0:
  for x,y in [(32,39),(46,38)]:
   d.rectangle((x-1,y-1,x+4,y+2),ink)
   d.rectangle((x,y,x+3,y+2),'#ee42ff')
   d.rectangle((x+1,y,x+2,y+1),'#fff5ff')
  d.polygon([(41,72),(44,70),(44,67),(46,69),(49,65),(49,69),(51,69),(48,73),(44,75),(41,75)],'#a0edff')
  d.polygon([(43,73),(47,69),(47,71),(49,70),(46,74),(43,74)],'#f5ffff')
 if i==1:
  for s in (1,-1):
   def shape(points,c):d.polygon([(130+s*(x-130),y) for x,y in points],c)
   shape([(112,70),(117,72),(124,75),(125,79),(126,81),(124,82),(108,82),(108,79),(110,78),(112,75)],'#f182f9')
   shape([(109,81),(112,77),(113,79),(115,78),(115,74),(118,78),(119,81),(121,80),(122,82),(109,82)],'#ffbaff')
   shape([(112,82),(114,79),(114,81),(116,80),(117,82)],'#fff0ff')
   shape([(112,69),(123,74),(123,75),(117,73),(112,71)],ink)
  for x,y,c in [(86,15,'#aff6ff'),(169,15,'#ff64fb')]:
   d.rectangle((x-1,y-1,x+4,y+2),ink)
   d.rectangle((x,y,x+3,y+1),c)
   d.point((x+1,y),'#ffffff')
  d.line([(130,47),(130,59),(129,61)],'#c2ffff',2)
  d.line((130,50,130,57),'#ffffff')
  for x,y,s in [(236,67,-1),(23,69,1)]:
   def blade(points,c):d.polygon([(x+s*u,y+v) for u,v in points],c)
   blade([(-2,0),(1,0),(3,7),(8,5),(9,8),(5,10),(9,19),(3,20),(1,11),(-4,12),(-5,9),(0,8)],ink)
   blade([(0,2),(1,5),(1,7),(-1,3)],'#b37253')
   blade([(-4,10),(7,6),(7,7),(-4,11)],'#c89c70')
   blade([(2,11),(4,10),(7,18),(5,19)],'#766482')
   d.line((x+2*s,y+11,x+5*s,y+18),'#d4ecf1')
  d.rectangle((244,60,248,67),'#921632')
  d.rectangle((246,64,247,68),'#790f2b')
 if i==2:
  d.point((124,61),'#ff9bff')
 if i:
  out=Image.new('RGB',(600,92),'#18141f')
  d=ImageDraw.Draw(out)
  for x,h,w in [(12,37,21),(70,19,12),(168,40,16),(236,23,24),(310,12,29)]:
   d.polygon([(x,h),(x+w//2,h-6),(x+w,h),(x+w,91),(x,91)],'#14101b')
   d.rectangle((x+w//2,h,x+w,91),'#100d17')
   d.polygon([(x,h),(x+w//2,h-6),(x+w,h),(x+w//2,h+4)],'#1d1823')
  for j in range(4):
   d.polygon([(0,55+8*j),(38,59+8*j),(69,58+8*j),(135,73+6*j),(208,75+6*j),(290,54+8*j),(341,48+8*j),(341,91),(0,91)],['#1d1823','#18141f','#14101b','#100d17'][j])
  for x,y in [(32,17),(102,29),(128,12),(152,43),(210,22),(283,37),(297,9)]:
   d.rectangle((x,y,x+1,y+1),'#211d28')
  for x in range(290,342):
   for y in range(92):
    c=out.getpixel((x,y))
    out.putpixel((x,y),tuple(max(v-2*((x-290)//12),l) for v,l in zip(c,(16,13,23))))
  out.paste(m,(342,0))
  m=out
 f='../ender_dragon_'+name+'.png'
 m.save(f)
 m=Image.open(f)
 print(f,m.size,m.mode,len(m.getcolors()),np.array(m)[:,:342].mean((0,1)))
 sheet.paste(m,[(226,0),(0,140),(0,240)][i])
sheet.resize((1800,996),0).save('art_check.png')
