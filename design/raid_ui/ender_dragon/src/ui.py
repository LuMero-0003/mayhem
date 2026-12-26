"""Obsidian Lord. All coordinates and sprite patterns are native texels."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageOps
src=Path(__file__).resolve().parent
out=src.parent
gui=out.parents[2]/'mod/src/main/resources/assets/mayhem/textures/gui'
boss=gui/'sprites/boss'
pal=dict(zip('kabcdefghijmnopqrsuv',('#'+v for v in
 '100c16 1b1422 2a2033 3b2f45 574360 806787 b39cb7 644e56 998076 d8c9b4 fff1bd 482052 732e88 a334c4 e040ff ff9bff ffdcff d4ffff 65dceb 337498'.split()),strict=True))
def start(w,h):
 global im,d
 im=Image.new('RGBA',(w,h))
 d=ImageDraw.Draw(im)
def rect(c,*p):d.rectangle(p,pal[c])
def line(c,*p):d.line(p,pal[c])
def poly(c,*p):d.polygon(p,pal[c])
def stamp(x,y,rows):
 for j,row in enumerate(rows.split()):
  for i,c in enumerate(row):
   if c!='.':d.point((x+i,y+j),pal[c])
def mirror():
 w=im.width//2
 im.paste(ImageOps.mirror(im.crop((0,0,w,im.height))),(w,0))
def outline():
 global im,d
 a=im
 start(*a.size)
 for xy in [(1,0),(-1,0),(0,1),(0,-1)]:
  im.paste(pal['k'],xy+(xy[0]+a.width,xy[1]+a.height),a)
 im.alpha_composite(a)
def save(name):
 im.save(out/(name+'.png'))
 a=Image.open(out/(name+'.png'))
 assert a.mode=='RGBA' and set(v for _,v in a.getchannel('A').getcolors())<={0,255}
 print(name,a.size,a.mode)
def shard(x,y,h,hot=False):
 rect('k',x-2,y+1,x+2,y+h)
 rect('k',x-1,y,x+1,y+h)
 rect('p',x-1,y+2,x+1,y+h-1)
 line('r',x-1,y+1,x+1,y+1)
 line('s' if hot else 'q',x-1,y+2,x-1,y+h-2)
 line('r' if hot else 'o',x+1,y+2,x+1,y+h-1)
 if hot:line('q',x,y+2,x,y+h-1)
def head(cx,y,horns=False,small=False):
 # Paired cheek plates, inset sockets and a projecting squared muzzle.
 for flip in (False,True):
  def half(x,t,rows):
   for j,row in enumerate(rows.split()):
    for i,c in enumerate(row):
     if c!='.':
      u=x+i
      d.point((cx-1-u if flip else cx+u,y+t+j),pal[c])
  if horns:
   half(5,0,"""
       .....kkkk
       ....kjihk
       ...kjiigk
       ..kjiihk.
       .kjiihk..
       kjihhk...
       kihgk....
       khgk.....""")
  half(0,0 if small else 1,"""
       ...kkkk
       kkkkddck
       qeddcccbkk
       pccccbaacek
       mabbcddecck
       cdddcbbbak
       cbbakkkkkdk
       akkkppqkack
       bckkqsrkabk
       dckkqrqkbck
       feedbbaack
       dcccbabbk
       baakacakk
       kkkkkkik
       ihakiik
       cbbagkk
       baaaak
       kkkkk""")
  if not small:
   half(0,14,"""
       ihakiik
       hgkkihk
       pmkkkgk
       agiigkk
       dcbbbk
       baaaak
       kkkkkk""")
def wing(hot):
 # Outer membrane and inner fan, with a broken trailing edge.
 poly('k',10,21,28,11,51,4,62,1,65,1,68,4,100,13,116,15,116,23,95,23,84,19,74,19,67,22,58,17,46,17,33,22,35,17,23,19,10,23)
 poly('m',18,20,59,5,105,17,104,22,81,17,70,20,58,15,44,16,36,20,38,15)
 poly('n',31,16,57,7,45,15,37,18,40,14)
 poly('n',46,15,61,6,66,20,57,15)
 poly('n',67,8,103,18,99,21,81,16,72,18)
 for x,y in [(24,19),(38,16),(51,14),(73,16)]:
  poly('n',x,y,x+9,y-3,x+12,y+3,x+7,y+2,x+5,y+4,x+4,y+1,x,y+3)
  line('o',x+2,y,x+7,y-2)
  line('k',x,y+3,x+4,y+1,x+5,y+4,x+7,y+2,x+12,y+3)
 for x,y in [(35,13),(47,10),(69,10),(86,14)]:
  line('p' if not hot else 'r',x,y+2,x+4,y+2,x+4,y,x+9,y)
  if hot:line('q',x+7,y,x+7,y+3,x+10,y+3)
 for x,y in [(31,22),(66,22),(91,22)]:
  poly('k',57,6,65,5,x+3,y,x-2,y)
  line('c',61,6,x,y-1)
  line('d',60,6,x-1,y-2)
 poly('k',10,22,27,10,54,3,61,1,69,3,103,12,117,12,116,17,96,17,61,7,28,15)
 poly('c',14,20,28,11,60,2,100,12,110,14,98,15,61,6,29,14)
 line('e',17,18,28,11,58,3,63,3,98,12)
 line('d',31,11,58,4)
 for x,y in [(28,11),(55,4),(65,5),(88,11)]:
  line('a',x,y,x+2,y+3)
  line('d',x+1,y,x+3,y+2)
 stamp(56,1,"""
 ...kkkkkkkk
 .kkfeedddck
 keddcbbbback
 kdcbbaakkkk
 .kbbakk
 ..kak""")
 stamp(51,1,"""
 ...kkk
 .kkjhk
 kjihk
 khgk""")
 for x,y in [(76,16),(80,17),(94,18),(41,16)]:
  poly('k',x,y,x+2,y+5,x-1,y+5)
def rail(hot):
 rect('k',21,22,123,36)
 line('d',23,22,123,22)
 line('e',23,35,123,35)
 for x in range(25,120,14):
  line('b',x,35,x+5,35)
  line('c',x+2,22,x+7,22)
  poly('k',x,34,x+9,34,x+5,37,x+2,37)
  line('q' if hot else 'd',x+1,35,x+6,35)
  line('p' if hot else 'c',x+2,36,x+4,36)
 for x in (105,):
  rect('k',x,35,x+5,40)
  rect('h',x+1,36,x+3,39)
  line('i',x+1,36,x+1,38)
 rect('k',102,38,123,52)
 rect('d',103,39,123,51)
 line('e',103,39,119,39)
 line('b',108,51,123,51)
 rect('a',104,40,123,50)
 for y in (40,49):line('q' if hot else 'i',103,y,103,y+1)
def bar(hot):
 start(248,56)
 wing(hot)
 for x,y,h in [(94,10,9),(99,6,12),(104,8,10),(119,4,13),(122,0,17)]:
  shard(x,y,h,hot)
 for x,y in [(84,19),(91,16),(99,13),(106,11)]:
  poly('k',x-5,22,x,y,x+9,y-1,x+14,23)
  poly('c',x-3,21,x,y+1,x+7,y,x+10,21)
  line('e',x-2,20,x,y+1,x+6,y)
  line('p' if hot else 'b',x,21,x+3,y+3,x+8,y+3)
 rail(hot)
 if hot:
  for x,y in [(20,17),(46,12),(71,11),(84,15)]:
   line('p',x,y,x+4,y,x+4,y-2,x+8,y-2,x+8,y+2)
   line('q',x+4,y-2,x+7,y-2)
 mirror()
 if hot:
  head(107,0)
  head(140,0,True)
  shard(123,10,13,True)
  line("p",124,11,124,20)
 else:
  for x in (106,135):
   stamp(x,15,"""
     ...eddd
     ..dccbb
     .dccbaa
     .cbamop
     dbapppa
     capmaab
     bmaabcc""")
  head(124,0)
 # Crystal tail curling around left end.
 for x,y in [(21,28),(15,27),(10,24),(8,19)]:
  rect('k',x-5,y-5,x+4,y+6)
  rect('b',x-4,y-4,x+3,y+4)
  line('d',x-4,y-2,x-4,y+3,x+2,y+3)
  line('p' if hot else 'n',x-3,y+1,x,y+1,x,y-2)
 for x,y,h in [(3,13,10),(15,10,11),(8,6,14),(11,14,10)]:
  shard(x,y,h,hot)
 # Three articulated toes.
 for x,y in [(237,14),(232,11),(227,14)]:
  stamp(x,y,"""
 ...kkkkkk
 .kkeeddcck
 keddcccbbbk
 kdccbbbaabk
 kcbbaaaaak
 kbaaakkkk
 .kkkkddck
 kcddcccbk
 kdccbbbakk
 kcbbbaaaak
 kbaaaakkk
 .kkkkkkk
 kjjjjiihk
 kjiiiihgk
 kjiiihhgk
 kiiiihgk
 kiihhgk
 kihhgk
 khhgk
 khgk
 kgk
 kk""")
  if hot:line('q',x+1,y+5,x+4,y+5,x+4,y+3,x+7,y+3)
 for x in [22,224]:
  rect('k',x,23,x+1,34)
  line('e',x,24,x,33)
 im.paste((0,0,0,0),(24,24,224,34))
 assert im.crop((104,40,144,51)).getcolors()[0][0]==440
 assert im.crop((24,24,224,34)).getbbox() is None
 for box in [(22,22,226,24),(22,34,226,37),(22,24,24,34),(224,24,226,34)]:
  assert im.crop(box).getchannel('A').getextrema()==(255,255)
 save('bar_frame_'+str(int(hot)))

def card():
 start(168,248)
 rect('k',0,13,9,247)
 rect('k',0,13,83,17)
 rect('a',64,8,83,13)
 rect('k',0,238,83,247)
 for y in range(233,13,-11):
  stamp(1,y,"""
   kkdddeek
   keddccck
   edcccbba
   dcccbbaa
   cccbbaak
   ccbbaakk
   cbbakkbc
   bbakmbbc
   baknmbcc
   akoambbc
   knmabbcd
   kmbbbcdk""")
 for y in (35,93,162,201):
  line('p',2,y,2,y+7,5,y+7,5,y+14,3,y+14,3,y+19)
  line('q',3,y+7,5,y+7,5,y+10)
 for y in (16,65,121,144,182,222):
  stamp(0,y,"""
  kkkkkkkkkk
  kejjiihhgk
  kjiihhggkk
  kiihgkkkak
  kjiigkabbk
  kkjiihkack
  kakjihhkck
  kbkkihhgkk
  kbbkkihhgk
  kcbakkkihk
  kdcbbakkhk
  kedccbbakk""")
 for y in (54,112,172,231):
  shard(6,y-3,11)
  line("o",7,y,7,y+6)
  shard(2,y+1,9)
 for x in range(7,84,12):
  stamp(x,239,"""
  eddddcckkkkk
  ddccccbbakkk
  cccbbbaakndd
  bbbaaaakpacc
  aaaaakkmabbb
  kkkkbdcccbba
  cccbbbbbbaaa
  bbbaaaaakkkk""")
 for x in (2,57):
  stamp(x,238,"""
  kkkkkkkkkkkkkkkkkkk
  kjjiihhggkkddcccbbk
  kjiiihhhihhkkkkkkk
  kiihgkkkhiijiiihhgk
  kihgkbbbkkkhhhiiigk
  khgkbbbakkkkkkkkhhk
  kgkccbbak......kkgk
  kkddccbk""")
 shard(82,237,10,True)
 line("p",83,240,83,246)
 shard(77,240,7)
 for x,y in [(5,5),(10,10),(39,7),(63,4),(68,2),(81,0)]:
  shard(x,y,17-y)
 poly('k',11,16,24,10,37,4,44,4,69,10,83,12,83,17)
 poly('n',18,15,41,7,71,13,75,16,57,14,51,16,40,12,32,16)
 line('p',30,13,35,13,35,11,43,11,43,13,55,13,55,15,60,15)
 for x in (30,49,65):
  poly('k',38,6,43,6,x+3,17,x-2,17)
  line('d',41,7,x,16)
 poly('a',12,16,39,5,66,9,72,14,40,9)
 line('e',15,15,37,5,43,5,69,10)
 line('c',17,15,39,6,68,11)
 for x,y in [(34,6),(60,10)]:
  stamp(x,y,"""
  ....kkkkk
  ..kkjjiik
  kkjjiihgk
  kihhgkkk
  khgkk""")
 mirror()
 head(84,0,small=True)
 for y in (150,178):
  rect('k',10,y,157,y+1)
  line('d',10,y,157,y)
  for x in (10,149):line('h',x,y,x+8,y)
 im.paste('#211a29',(10,152,158,178))
 im.paste('#17131e',(10,180,158,238))
 assert im.crop((10,18,158,150)).getbbox() is None
 for box in [(10,152,158,178),(10,180,158,238)]:
  assert len(im.crop(box).getcolors())==1
 save('ender_dragon_frame')

def fill():
 start(200,10)
 ramp='370d50 52136b 701988 9024a5 ad2ac4 cd39df ed60f9 ff9bff'.split()
 for y,v in enumerate((5,7,6,5,4,4,3,2,2,1)):
  for x in range(200):
   t=(x+6*(y//5))%12
   n=v+int(t//2==y%5 and x%36<24)-int(abs(6-t)//2==y%5)
   d.point((x,y),'#'+ramp[min(7,n)])
 assert im.getchannel('A').getextrema()==(255,255)
 save('bar_fill')
def mark(broken):
 start(15,22)
 for x in (1,):
  stamp(x,6,"""
   ..j
   .jh
   .ih
   .ihg
   .ghg
   .bih
   .bhi
   .adc
   .adc
   .acdi
   .cdeiih
   .bcchhh
   ..abedd
   ....abb""")
 mirror()
 if broken:
  stamp(2,1,"""
  ...rqqp
  ..rqppon
  .qpooa..o
  .pom...nm
  .om..o.p
  ....pn
  .n......op
  ......mom
  .no..mom
  ..om.nm
  ...mam""")
  im.paste((0,0,0,0),(0,12,15,16))
  stamp(1,11,"""ho........on\n.n.........n""")
  stamp(1,15,"ih.........ih")
 else:
  stamp(3,1,"""
  ....r
  ...rsq
  ..rsqqp
  .rsqqppo
  rsqrrppon
  qprssrqon
  qprssrqon
  oppqrqpon
  .oppqpon
  ..opqon
  ...opn
  ....o
  ....p
  ....q
  ....p""")
 outline()
 save('bar_mark_broken' if broken else 'bar_mark')

icons={
'claw':"""
 ......edddcb
 ...edddcccbb
 .edccbbbaaac
 dccbbkiihkbc
 cbkiikjihkji
 bkjiikihgkih
 akihgkhg.kh
 .khg..g
 """,
'wingbeat':"""
 ..........ji
 ........edih
 .....eddccba
 ...edcckabbc
 .edccmkcmkbc
 dccmpkcbpokb
 bmnqkcbmnokb
 mppoacmnonka
 nonkaonm.ak
 m..baom
 ...a.m""",
'rush':"""
 ....p..q
 ..opq.pned
 ...neddcccb
 .pmdcccbbbeddd
 qncbakqqkccbbb
 .mbaakqrkaaaaa
 pomccbbaccccbk
 .nmbbbakihkih
 pombammmpp
 .n.bahihhhih
 ....cbbbbbaa
 """,
'crystal':"""
 ......s
 .....usu
 .....usu
 ....rqqqp
 ...rsqpppo
 ..rsqrrppon
 .rsqrssrqpon
 .qporrrqpoon
 ..opppqpoon
 ...nooqoon
 ....noqon
 .....non
 ......u
 ......s""",
'flight':"""
 ......cc
 ......pq
 ed....bb....de
 dcedbkqqkbdecd
 cnoccoppocconc
 nqpabcrrcbapqn
 pknaabqqbaankp
 ..m..dccd..m..
 .....qbbq
 .....abca
 ......pn
 ......q
 """}
def icon(name,rows):
 start(16,16)
 x,y={'flight':(1,1),'claw':(1,1),'rush':(1,2),'crystal':(2,1),'wingbeat':(1,1)}[name]
 stamp(x,y,rows)
 outline()
 if name=='flight':
  im.paste((0,0,0,0),(0,9,4,16))
  im.paste((0,0,0,0),(12,9,16,16))
  line('d',7,12,7,14)
  line('p',7,14,8,14)
 if name=='claw':
  for x,y in [(0,8),(4,9),(8,9)]:
   line('o',x,y+5,x+5,y)
   line('q',x+1,y+5,x+5,y+1)
   line('r',x+3,y+3,x+4,y+2)
 if name=='wingbeat':
  stamp(1,10,"""
   ............uu
   .......usssu.u
   ..usssu.....u
   .........usu
   .....uuus""")
 if name=='rush':
  line('p',0,8,4,8)
  line('q',1,5,4,5)
  for x,y in [(0,2),(0,12),(2,14)]:line('q',x,y,x+3,y)
 if name=='crystal':
  line('s',8,0,8,4)
  line('s',8,12,8,15)
  for x,y in [(2,2),(13,3),(3,11),(12,10)]:line('q',x,y,x,y+2)
 if name=='flight':
  for x,t in [(6,-1),(9,1)]:
   for j in range(6):
    a=x+t*(j//2)
    line('p',a,10+j,a+t,10+j)
    if j<5:line('r',a,10+j,a,10+j)
 save('icon_'+name)
def check():
 sheet=Image.new('RGBA',(520,432),'#88878a')
 for col in range(2):
  x=col*260
  def read(n):return Image.open((boss if col else out)/(('siege_giant_' if col else 'bar_')+n+'.png')).convert('RGBA')
  sheet.alpha_composite(Image.open(gui/'raid/boss/siege_giant_frame.png' if col else out/'ender_dragon_frame.png'),(x+46,5))
  for j in range(2):
   y=258+j*58
   sheet.paste('#201c23',(x+30,y+24,x+230,y+34))
   sheet.paste(read('fill').crop((0,0,140,10)),(x+30,y+24))
   sheet.alpha_composite(read('frame_'+str(j)),(x+6,y))
   sheet.alpha_composite(read('mark'),(x+123,y+18))
  sheet.alpha_composite(read('fill'),(x+30,378))
  for j,n in enumerate(('mark','mark_broken')):sheet.alpha_composite(read(n),(x+22+j*27,397))
  for j,(n,g) in enumerate(zip(icons,['fist','upheaval','charge','boulder','leap'])):
   sheet.alpha_composite(Image.open(gui/f'sprites/icon/giant_{g}.png' if col else out/f'icon_{n}.png').convert('RGBA'),(x+90+j*31,400))
 sheet.resize((2080,1728),0).save(src/'ui_check.png')
if __name__=='__main__':
 card()
 fill()
 for phase in (False,True):
  bar(phase)
  mark(phase)
 for n,r in icons.items():icon(n,r)
 check()

