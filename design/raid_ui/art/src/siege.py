from PIL import Image,ImageDraw
import numpy as np
from pathlib import Path
import os
os.chdir(Path(__file__).parent)
def raw(i):return Image.open(f'siege_raw{i}.png').convert('RGB')
def palette(im,n):
 a=np.array(im.quantize(n,method=0,kmeans=3,dither=0).convert('RGB'))
 # suppress isolated intermediate shades surrounded by a single dominant color
 b=np.pad(a.astype(int),((1,1),(1,1),(0,0)),mode='edge')
 sides=np.stack([b[1:-1,:-2],b[1:-1,2:],b[:-2,1:-1],b[2:,1:-1]])
 median=np.median(sides,axis=0)
 for s in sides:
  mask=((s==median).all(2))&((abs(a-s).max(2)<45)|((sides==s).all(3).sum(0)==4))
  a[mask]=s[mask]
 return Image.fromarray(a)
def save(i,m):
 name=['boss_giant_art','boss_card_frame','boss_giant_banner_win','boss_giant_banner_lose'][i]
 f=Path('../'+name+'.png')
 m.save(f,optimize=True)
 im=Image.open(f)
 print(name,im.size,im.mode,len(im.getcolors()),f.stat().st_size)
 assert im.size==[(148,132),(168,248),(600,92),(600,92)][i]
 if i==1:
  assert im.crop((10,18,158,150)).getchannel('A').getextrema()==(0,0)
  assert set(np.unique(np.array(im)[:,:,3]))=={0,255}
  for y,h in [(152,26),(180,58)]:assert len(im.crop((10,y,158,y+h)).getcolors())==1
 im.resize((im.width*4,im.height*4),0).save(f'siege_check{i}.png')
m=palette(raw(0).crop((5,5,1180,1053)).resize((148,132),0),40)
d=ImageDraw.Draw(m)
for x,y in [(76,54),(82,55)]:
 d.rectangle((x,y,x+2,y+2),'#2bf380')
 d.point((x+1,y+1),'#a1ffc3')
# broken chain hanging off the spiked cuff
for x,y in [(132,61),(133,68),(135,75)]:
 d.rectangle((x,y,x+5,y+7),'#1d131c')
 d.rectangle((x+1,y+1,x+4,y+6),'#57414a')
 d.rectangle((x+2,y+2,x+3,y+5),'#23181c')
 d.line((x+1,y+1,x+3,y+1),'#d6aa82')
 d.line((x+1,y+2,x+1,y+4),'#98756a')
 d.line((x+3,y+5,x+4,y+9),'#211821',2)
 d.line((x+3,y+5,x+4,y+8),'#806164')
save(0,m)
src=raw(1)
ink='#17121b'
m=Image.new('RGB',(168,248),ink)
def part(box,x,y,w,h):m.paste(src.crop(box).resize((w,h),0),(x,y))
part((17,10,1007,200),0,0,168,18)
for x,l,r in [(0,18,78),(158,947,1007)]:
 part((l,200,r,899),x,18,10,132)
 part((l,900,r,1424),x,150,10,88)
part((15,1420,1009,1513),0,238,168,10)
# remove generated shadow matte
alpha=Image.new('L',m.size,255)
# stepped silhouette
for x in range(168):
 y=next(y for a,y in [(71,0),(62,2),(52,5),(38,8),(31,10),(23,12),(13,10),(3,7),(0,14)] if min(x,167-x)>=a)
 if y:alpha.paste(0,(x,0,x+1,y))
 alpha.paste(255,(x,y,x+1,18))
 m.putpixel((x,y),(23,18,27))
alpha.paste(0,(10,18,158,150))
m.paste(ink,(10,18,158,150))
m.paste(ink,(0,0,168,248),Image.eval(alpha,lambda p:255-p))
m=palette(m,23).convert('RGBA')
m.putalpha(alpha)
d=ImageDraw.Draw(m)
for x in (0,158):
 d.line((x,18,x,237),ink);d.line((x+9,18,x+9,237),ink)
 for y in (18,25,32):
  a=x+2
  d.rectangle((a,y,a+5,y+7),ink)
  d.rectangle((a+1,y+1,a+4,y+6),'#524956')
  d.rectangle((a+2,y+2,a+3,y+5),ink)
  d.line((a+1,y+1,a+3,y+1),'#b3a393')
  d.line((a+2,y+5,a+2,y+9),'#857674')
for y in (150,178):
 d.rectangle((10,y,157,y+1),ink)
 d.line((10,y,157,y),'#877064')
 for x in range(19,158,21):d.point((x,y),ink)
d.rectangle((10,152,157,177),'#211b23')
d.rectangle((10,180,157,237),'#17151d')
for x in (78,86):
 d.rectangle((x-1,7,x+4,12),ink)
 d.rectangle((x,8,x+3,11),'#2ad780')
 d.rectangle((x+1,9,x+2,10),'#7cffad')
d.rectangle((10,18,157,149),(0,0,0,0))
save(1,m)
preview=m.copy()
preview.paste(Image.open('../boss_giant_art.png'),(10,18))
preview.save('siege_composite.png')
for i in (2,3):
 a=np.array(raw(i).resize((276,92),0))
 b=np.empty((92,600,3),float)
 b[:,324:]=a
 # continue the coliseum in deep shade using the far wall
 strip=np.array(Image.fromarray(a[:,198:]).resize((324,108),0))[6:98,::-1]
 b[:,:324]=strip
 x=np.arange(600)
 base=np.array([15,12,23])
 shade=np.interp(x,[0,200,290,323,324,345,380,402],[.065,.08,.11,0,0,.14,.84,1])
 b=base+(b-base)*shade[None,:,None]
 m=Image.new('RGB',(600,92))
 m.paste(palette(Image.fromarray(b[:,342:].astype('uint8')),38),(342,0))
 ramp=np.array([[16,13,23],[20,16,27],[24,20,31],[29,24,35],[33,29,40]],dtype=np.uint8)
 lum=b[:,:342].mean(2)
 m.paste(Image.fromarray(ramp[np.digitize(lum,[17,21,26,31])]))
 d=ImageDraw.Draw(m)
 if i==3:
  for j in range(5):
   x=454+4*j
   d.line([(x+1,50),(x,56),(x,63)],'#392934',2)
   if j in (1,2,4):
    d.rectangle((x,61+j%2,x+1,63),'#325440')
  d.line((462,61,462,63),'#49b866')
  d.point((463,63),'#85ee91')
 else:
  for j in range(5):
   x=460+4*j
   d.line([(x+1,36),(x,42),(x+1,48)],'#1ce56b',2)
   d.point((x,42),'#91ffa8')
 save(i,m)

