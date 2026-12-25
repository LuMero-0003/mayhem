"""Draw the Siege Giant HUD at native resolution. Run with Python and Pillow."""
from pathlib import Path
from random import Random
from PIL import Image, ImageDraw

root = Path(__file__).resolve().parents[2]
out = root / 'mod/src/main/resources/assets/mayhem/textures/gui/sprites/boss'
preview = root / 'design/models/siege_giant/preview/bossbar.png'
out.mkdir(parents=True, exist_ok=True)
preview.parent.mkdir(parents=True, exist_ok=True)
# Iron, limestone, oak, moss and fracture light, dark to light.
colors = dict(zip('kabcdefghijmnopqrstABCDE', (
    '151319 27242a 39353a 514b4e 736a68 a6988a '
    '59483d 84705d b2997e ceb69a f2dec1 '
    '503224 80502d aa703e d49955 '
    '39401b 5b6221 84872d b2ae48 '
    '12533c 159653 27ed78 79ffa3 ddffdb').split()))
def ink(c):
    return '#' + colors[c] if c else (0,0,0,0)

def start(w,h):
    global im,d
    im = Image.new('RGBA',(w,h))
    d = ImageDraw.Draw(im)

def box(x,y,X,Y,c):
    d.rectangle((x,y,X,Y),fill=ink(c))

def line(c,*points):
    d.line(points,fill=ink(c))

def dot(x,y,c):
    d.point((x,y),fill=ink(c))

def save(name):
    # Close exposed edges, including the tips of fractured stone and metal.
    if name!='fill':
        w,h=im.size
        for x in range(w):
            for y in range(h):
                if im.getpixel((x,y))[3] and any(
                    not (0<=u<w and 0<=v<h) or not im.getpixel((u,v))[3]
                    for u,v in ((x-1,y),(x+1,y),(x,y-1),(x,y+1))
                ):
                    dot(x,y,'k')
    im.save(out / ('siege_giant_'+name+'.png'))

def stud(x,y):
    box(x,y,x+2,y+2,'k')
    box(x,y,x+1,y+1,'d')
    line('e',x,y,x+1,y)

def slab(x,y,w,h,pal='fghij'):
    s,b,m,l,t = pal
    X,Y=x+w-1,y+h-1
    box(x-1,y-1,X+1,Y+1,'k')
    box(x,y,X,Y,s)
    box(x,y,X-1,Y-1,m)
    line(l,x,Y-2,x,y,X-1,y)
    line(b,x+1,Y-1,X-1,Y-1,X-1,y+1)
    line(t,x,y,x+w//2,y)
    if w>5 and h>3:
        dot(X-2,y+1,l)
        dot(x+2,Y-1,m)
        if h>5:
            line(b,x+2,y+2,x+3,y+2)
            dot(X-3,Y-2,l)

iron='abcde'
def rock(x,y,w,h,damage=0):
    slab(x,y,w,h,iron if phase>=damage and damage else 'fghij')

def moss(x,y):
    for i,n in enumerate([2,3,5,3,2,4,2,1]):
        line('r',x+i,y,x+i,y+n-1)
        if n>=3: dot(x+i,y+n-1,'q')
        if i in (1,2,3,5): dot(x+i,y,'s')
    dot(x+2,y,'t')

def crack(*pts):
    if phase==2:
        d.line(pts,fill=ink('A'),width=4)
        d.line(pts,fill=ink('C'),width=2)
        line('D',*pts)
    else:
        line('A',*[v+(i%2) for i,v in enumerate(pts)])
        line('C',*pts)

def chain(x,y):
    heights=[0,2,3,4,4,3,2,0]
    for i,h in enumerate(heights):
        a=x+i*2
        box(a-1,y+h-1,a+2,y+h+1,'k')
    for i,h in enumerate(heights):
        a=x+i*2
        line('d',a,y+h,a+1,y+h)
        dot(a,y+h,'e' if i%2 else 'c')

def ram():
    # Stepped oak shaft, with the steel shoe nearest the viewer.
    box(10,12,97,22,'k')
    box(11,13,96,21,'m')
    for y,c in enumerate('pponmnoon',13):
        line(c,11,y,96,y)
        for _ in range(6):
            x=rng.randrange(13,88)
            line(rng.choice('mnop'),x,y,x+rng.randrange(1,7),y)
    for x in (26,53,80):
        if phase and x==53:
            slab(x,12,7,5,iron)
            slab(x+3,18,7,5,iron)
            stud(x+2,13)
            continue
        slab(x,11,7,12,iron)
        stud(x+2,13)
        stud(x+2,19)
    moss(16,13)
    moss(70,13)

    chain(33,11)
    chain(60,11)
    if phase==2: crack(39,16,39,18,43,18,43,21)
    slab(9,16,13,20,iron)
    slab(3,14,13,22,iron)
    slab(1,17,5,16,iron)
    line('b',6,18,6,32)
    for y in (17,29):
        stud(10,y)
        stud(18,y+1)
    line('a',8,24,12,24,12,25,14,25)
    if phase==2: crack(9,14,9,21,5,21,5,26,8,26,8,34)

def wall():
    for i in range(8):
        x=148+i*10
        rock(x,17,10,6,1 if i%3==0 else 2)
        if i not in ([2,5] if phase else []):
            rock(x+1,13,6,5,2)
    for x in (158,189,218): moss(x,16)
    if phase: crack(181,14,181,18,177,18,177,22)
    if phase==2: crack(211,14,211,19,214,19,214,22)
    chain(189,11 if not phase else 12)
    # Tower with a recessed arrow slit.
    rock(226,14,19,22,1)
    for y in (18,24,30):
        line('a' if phase else 'g',226,y,244,y)
        dot(229+(y%4)*3,y+1,'c' if phase else 'i')
        line('a' if phase else 'g',229+(y%4)*3,y,229+(y%4)*3,y+5)
    box(233,19,238,29,'k')
    box(234,18,237,30,'k')
    box(235,20,236,28,'C' if phase else 'A')
    rock(224,31,11,6,2)
    rock(235,31,11,6,1)
    if not phase:
        rock(224,9,22,7)
        for x,y in [(224,4),(232,6),(241,3)]:
            rock(x,y,5,7)
        moss(238,11)
        crack(225,12,229,12,229,16,231,16,231,21)
    else:
        slab(224,12,22,5,iron)
        for x,y in [(225,9),(230,7),(234,8),(238,5),(242,9)]:
            box(x,y,x+2,12,'k')
            box(x+1,y+1,x+1,12,'B')
        box(226,11,244,13,'B')
        box(229,10,241,12,'C')
        line('D',231,11,239,11)
        for x,y in [(230,8),(234,9),(238,6)]:
            line('C',x+1,y,x+1,10)
            dot(x+1,10,'D')
        if phase==2:
            line('D',232,12,238,12)
            line('E',234,11,237,11)
        rock(224,10,4,6,1)
        rock(242,9,4,6,1)
        crack(239,13,239,16,242,16,242,24,240,24,240,31)
        if phase==2: crack(228,16,228,22,225,22,225,28,230,28,230,35)
def hood():
    for x in (90,144):
        rock(x,14,14,9,1)
        rock(x+3,9,9,7,2)
        moss(x+4,10)
    for x in (100,134):
        rock(x,6 if x==100 else 8,14,15 if x==100 else 13,1)
        rock(x-2,16,12,7,2)
    box(109,5,138,22,'k')
    rock(112,1,13,7,1)
    rock(125,1,10,7,2)
    for x in (107,133):
        rock(x,5,8,10,2)
        rock(x-1,14,8,8,1)
    box(115,7,132,21,'k')
    box(116,10,131,18,'a')
    box(118,18,129,19,'b')
    line('c',119,18,128,18)
    rock(114,4,20 if not phase else 12,5,2)
    if phase: rock(127,3,6,5,1)
    for x in (118,126):
        box(x-1,11,x+4,16,'A' if phase else 'k')
        box(x,12,x+3,15,'C')
        box(x+1,12,x+2,14,'D')
        if phase==2: box(x,12,x+3,14,'E')
    for x in (115,132):
        line('b',x,10,x,15)
        dot(x,10,'d')
    line('c',120,19,127,19)
    moss(104,6)
    crack(135,6,135,10,141,10,141,15,147,15)
    if phase: crack(102,13,110,13,110,9,112,9,112,5)
    if phase==2: crack(124,2,124,5,121,5,121,8)
    for x in (109,131): rock(x,19,8,4,2)
    slab(117,20,14,4,iron)

def rail():
    box(22,22,225,36,'k')
    for y in (22,34):
        line('d' if y==22 else 'k',23,y,224,y)
    line('c',23,35,224,35)
    for x in range(24,224,10):
        line('e' if phase<2 else 'd',x,35,x+5,35)
        line('b',x+7,35,x+9,35)
        line('b',x,22,x+2,22)
    for x in (25,48,75,97,144,168,195,218):
        box(x,34,x+4,37,'k')
        box(x+1,35,x+3,36,'c')
        dot(x+2,35,'e')
    for x in (22,225):
        line('k',x,22,x,36)
        line('d',x,24,x,33)
    for x in (34,59,113,126,180,206):
        box(x,34,x+7,37,'k')
        line('b',x+1,36,x+6,36)
        line('d',x+1,35,x+6,35)
        line('ABC'[phase],x+2,35,x+5,35)
    for x in (105,138):
        box(x-1,36,x+4,40,'k')
        line('e',x,36,x,39)
        line('c',x+3,36,x+3,39)
    slab(103,39,42,13,iron)
    box(104,40,143,50,'k')
    for x in (102,144):
        box(x,41,x+1,49,'b')
        dot(x,42,'e')
        dot(x,48,'d')
    line('d',110,51,137,51)
    for x in (103,144):
        line('k',x-1 if x==103 else x+1,41,x-1 if x==103 else x+1,49)
        for y in (40,49):
            dot(x,y,'e')
            dot(x,y+1,'c')

def frame(p):
    global phase,rng
    phase=p
    rng=Random(13)
    start(248,56)
    wall()
    ram()
    hood()
    rail()
    if phase==2:
        for x,y,w,h in [(19,3,6,5),(50,6,4,3),(85,2,7,6),(153,2,5,4),
                        (172,5,4,4),(205,2,7,6),(220,4,4,3)]:
            slab(x,y,w,h)
            line('C',x,y+h-1,x+w-2,y+h-1)
    box(24,24,223,33,None)
    save('frame_'+str(p))

def marker(broken):
    start(15,22)
    if broken:
        for x,dx in [(4,-1),(10,1)]:
            for y in range(8,19):
                if 10<=y<=13: continue
                a=x+dx*(2 if y in (9,14,15) else 1 if y<17 else 0)
                box(a-1,y-1,a+1,y+1,'k')
            for y in (8,9,14,15,16,17,18):
                a=x+dx*(2 if y in (9,14,15) else 1 if y<17 else 0)
                dot(a,y,'e' if y==14 else 'd')
        slab(2,17,4,3,iron)
        slab(9,18,4,3,iron)
    else:
        for x in (3,7,11):
            box(x-1,6,x+1,19,'k')
            line('d',x,7,x,18)
            dot(x,10,'e')
        slab(2,16,11,4,iron)
        stud(6,17)
    slab(1,4,13,4,iron)
    if broken:
        for x,dx in [(4,-1),(10,1)]:
            box(min(x+2*dx,x+3*dx),9,max(x+2*dx,x+3*dx),10,'k')
            line('k',x+4*dx,10,x+4*dx,13)
            line('k',x+2*dx,11,x+2*dx,13)
            line('d',x,7,x+dx,9,x+3*dx,10)
            line('e',x+dx,9,x+3*dx,10)
            line('d',x,17,x+dx,15,x+3*dx,13)
            line('e',x+dx,14,x+3*dx,13)
            dot(x+3*dx,12,'k')
            dot(x+3*dx,11,'k')
    for y,r in enumerate([2,3,4,4,4,4,3,2,1,0]):
        box(7-r,y,7+r,y,'k')
        if r>0: box(8-r,y,6+r,y,'e' if y<4 else 'c')
    box(5,2,9,6,'k')
    box(6,3,8,5,'C')
    dot(6,3,'E')
    if broken:
        line('C',5,4,5,1,6,1)
        line('D',8,6,9,3,9,1)
        line('k',7,2,7,4,6,5,6,7)
    save('mark_broken' if broken else 'mark')

def fill():
    start(200,10)
    jade=['07332e','08503e','096347','0a7950','119357','26b96b','56d988']
    for x in range(200):
        for y,v in enumerate([4,6,5,4,3,3,2,2,1,0]):
            facet=((x+y)//9*7+(x-y)//13*3)%5
            n=v+(-1 if facet==0 else 1 if facet==2 else 0)
            dotcolor='#'+jade[max(0,min(6,n))]
            d.point((x,y),fill=dotcolor)
    save('fill')

for p in range(3): frame(p)
fill()
marker(False)
marker(True)

def read(name,size):
    a=Image.open(out / ('siege_giant_'+name+'.png'))
    assert a.mode=='RGBA' and a.size==size
    assert {v for _,v in a.getchannel('A').getcolors()} <= {0,255}
    return a

energy=read('fill',(200,10))
assert energy.getchannel('A').getextrema()==(255,255) and len(energy.getcolors())==7
marks=[read(n,(15,22)) for n in ('mark','mark_broken')]
sheet=Image.new('RGBA',(264,384))
for p,width in enumerate((200,120,50)):
    f=read('frame_'+str(p),(248,56))
    for rect in ((24,24,224,34),(0,38,99,56),(150,38,248,56)):
        assert f.crop(rect).getchannel('A').getextrema()==(0,0)
    assert f.crop((105,40,143,50)).getcolors()==[(380,(21,19,25,255))]
    for rect in ((22,22,226,24),(22,34,226,37),(22,24,24,34),(224,24,226,34)):
        assert f.crop(rect).getchannel('A').getextrema()==(255,255)
    for j,bg in enumerate(('#84caff','#868487')):
        row=Image.new('RGBA',(264,64),bg)
        row.paste('#201c23',(32,28,232,38))
        row.paste(energy.crop((0,0,width,10)),(32,28))
        row.alpha_composite(f,(8,4))
        for x in (132,66):
            row.alpha_composite(marks[int(width<x)],(8+24+x-7,4+18))
        sheet.paste(row,(0,(3*j+p)*64))
sheet.resize((1056,1536),Image.Resampling.NEAREST).save(preview)
print('Six sprites verified')

