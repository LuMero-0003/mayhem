"""Draw job frames at native resolution. Run with Python + Pillow."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter


src = Path(__file__).resolve().parent
art = src.parent
palettes = """
knight 101326 263858 435e89 7fb2e6 bedfff f3ffff 163a84 2865bf 4d96fd
gladiator 210e1a 572231 973736 e8605e ff9480 844223 cd7936 ffd36a fff1b1
assassin 100a20 27143f 532974 b48cff ecd9ff ffffff 8153bf 484064
blood_knight 1b0915 440f23 831327 e04458 ff7980 ffc1ae af0b24 650824
brawler 29121a 70332b c55823 ff9a4a ffc375 fff0cd f2c18a b57452
destroyer 20161c 412e34 72504a d8a052 ffc154 fff491 a67958 ff8424
lancer 071b28 093846 157779 4fd0c0 92fff0 ecfff9 b57829 ffdb70 318ca2
captain 08152c 112d54 2566a0 55a8f0 b0e8ff 824125 c78028 ffcb53 fff2a8
marksman 10190f 183c22 429039 86d65c d4fc80 563421 91542a d79346 fff3bd
elementalist 1b1023 89221a e64a1a ff8a5c ffdb63 124067 148bbd 53ebff efffff
chronomancer 120d2b 2d1b57 5443ab 8f8cff d2beff fff3ff 7650d9 b463fb
priest 321d20 834524 c68128 ffdc78 fff1b0 fffff3 ccc6de f8a725
summoner 051e1c 063f35 128658 5ddc94 b1ffd5 f1ffe0 20bb72 b68538 ffe786
engineer 211222 552b2c 994426 e0935c ffc078 fff1bd 3a4153 7e97a7 60e2ff
""".strip().splitlines()

# Local pixel coordinates. The same drawing primitives serve all four corners.
def box(c,x,y,u,v):
    pen.rectangle((x,y,u,v),c)
def line(c,*points):
    pen.line(points,c)
def poly(c,*points):
    pen.polygon(points,c)
def disk(c,x,y,r):
    pen.ellipse((x-r,y-r,x+r,y+r),c)
def dot(c,x,y):
    pen.point((x,y),c)

def strip(j,t,lit,cold):
    # Outer rim, two facets, inner bevel, inner keyline.
    a,b,c = (3,2,1) if lit else (1,2,3)
    if j=='knight':
        if t==3: b=1
        if t==2: b=4
    elif j=='gladiator':
        a,b,c=(6,2,1) if lit else (1,2,6)
        if t in (0,1): b=3
    elif j=='assassin':
        a,b,c=(2,1,3) if lit else (6,1,2)
    elif j=='blood_knight':
        a,b,c=(3,6,1) if lit else (1,2,6)
    elif j=='brawler':
        a,b,c=(7,4,3,3,4,3,3,3)[t],(3,7,4,3,3,4,3,3)[t],(2,2,7,3,2,2,3,2)[t]
        if not lit: a,c=c,a
    elif j=='destroyer':
        a,b,c=(6,2,1) if lit else (1,2,6)
        if t==2: b=1
        if t==3: a=2
        if t==1: a=3
    elif j=='lancer':
        a,b,c=(3,2,1) if lit else (1,2,3)
        if t==1: b=3
    elif j=='captain':
        a,b,c=(3,3,2,2,1,3,2,1)[t],(3,2,2,1,3,2,1,4)[t],(2,2,1,3,2,1,3,2)[t]
    elif j=='marksman':
        a,b,c=(2,2,1,7,7,6,1,2)[t],(6,1,2,2,1,6,6,6)[t],(5,5,5,1,2,2,1,5)[t]
    elif j=='elementalist':
        a,b,c=(7,6,5) if cold else (3,2,1)
        if not lit: a,c=c,a
    elif j=='chronomancer':
        a,b,c=3,1,2
        if t==0: b=c=4
        if t==4: b=3
    elif j=='priest':
        a,b,c=(5,3,2) if lit else (2,3,5)
    elif j=='summoner':
        a,b,c=(2,1,1,2,2,2,2,2)[t],(1,3,1,1,2,1,1,1)[t],(2,1,3,3,2,2,2,2)[t]
    elif j=='engineer':
        if t==0: a=b=c=1
        if t==1: b=3
    return 0,a,b,c,0

def bolt(x,y):
    disk(0,x,y,2)
    disk(2,x,y,1)
    dot(5,x,y-1)
    dot(4,x,y)

def gear(x,y):
    for dx,dy in ((0,6),(0,-6),(6,0),(-6,0),(4,4),(-4,-4),(4,-4),(-4,4)):
        box(3,x+dx-1,y+dy-1,x+dx+1,y+dy+1)
    disk(1,x,y,5)
    disk(3,x,y,4)
    disk(0,x,y,3)
    disk(6,x,y,2)
    disk(7,x,y,1)
    dot(5,x,y)

def corner(j,right,bottom):
    if j=='knight':
        box(2,7,7,20,12)
        box(2,7,7,12,20)
        box(0,5,5,15,15)
        box(3,6,6,14,14)
        box(2,7,7,14,14)
        box(3,7,7,13,13)
        bolt(10,10)
        for x,y in ((18,9),(9,18)):
            dot(4,x,y)
            dot(1,x,y+1)
    elif j=='gladiator':
        line(6,8,22,8,9,9,8,22,8)
        for k in [0,7]:
            poly(6,10+k,8,12+k,4,16+k,3,15+k,6,13+k,8)
            line(7,10+k,8,14+k,5)
            poly(6,8,10+k,4,12+k,3,16+k,6,15+k,8,13+k)
            line(7,8,10+k,5,14+k)
        poly(6,3,3,8,4,10,9,5,8)
        line(7,3,3,8,8)
        disk(5,10,10,3)
        disk(3,10,10,2)
        dot(8,9,9)
    elif j=='assassin':
        poly(7,1,1,12,7,14,12,12,14,7,12)
        poly(3,1,1,12,7,13,12)
        line(5,2,2,11,11)
        line(2,6,14,14,6)
        line(0,7,15,15,7)
        line(6,8,15,15,8)
        disk(1,12,12,2)
        disk(3,12,12,1)
    elif j=='blood_knight':
        poly(2,3,2,10,7,15,7,11,11,7,15,7,10)
        poly(6,8,10,1,9,5,12,7,18)
        poly(6,10,8,9,1,12,5,18,7)
        line(3,3,2,9,8,14,7)
        line(3,2,9,7,10)
        if not bottom:
            for x,y in ((14,22),(22,14),(5,19)):
                line(6,x,10,x,y)
                box(6,x-1,y-2,x+1,y)
                dot(2,x,y+1)
                dot(4,x-1,y-1)
                dot(3,x,y-2)
    elif j=='brawler':
        poly(2,9,9,5,5,1,4,3,10,7,13,4,18,2,19,6,20,9,16)
        poly(3,9,9,13,4,18,3,21,1,20,5,16,7,12,10)
        line(4,5,6,3,5,5,9)
        box(7,7,7,14,14)
        for i in range(4):
            line([7,6,5,6][i],6+i,11+i,11+i,6+i)
        line(1,10,15,15,10)
        for k in (16,20):
            poly(6,k,9,k+2,9,k+4,11,k+2,11)
            poly(6,9,k,9,k+2,11,k+4,11,k+2)
    elif j=='destroyer':
        poly(2,5,8,8,5,18,5,21,8,20,13,15,13,13,16,13,21,6,21,5,19)
        line(6,6,9,9,6,17,6)
        line(1,7,20,12,20,12,15,15,12,19,12)
        line(7,6,7,10,11,9,14,11,16,9,20)
        line(4,10,11,14,10,16,7,19,7)
        line(5,10,11,12,10)
        if right and not bottom:
            poly(255,0,0,16,0,16,6,12,7,12,10,9,10,8,14,5,15,0,15)
    elif j=='lancer':
        poly(2,1,1,14,6,10,8,8,10,6,14)
        poly(4,1,1,14,6,9,7)
        line(5,2,2,9,9)
        for k in (0,3):
            line(0,7+k,12+k,12+k,7+k)
            line(7,8+k,12+k,12+k,8+k)
    elif j=='captain':
        poly(6,5,9,9,5,19,5,19,12,13,12,12,13,12,19,5,19)
        line(7,6,10,10,6,18,6)
        line(5,6,17,10,17,10,12,12,10,17,10,17,6)
        disk(5,10,10,3)
        disk(2,10,10,2)
        dot(4,10+ (1 if right else -1),10+ (1 if bottom else -1))
    elif j=='marksman':
        poly(2,2,2,8,3,11,6,11,11,6,11,3,8)
        poly(3,2,2,8,3,10,5,11,10)
        line(1,4,4,12,12)
        poly(2,11,9,15,4,21,4,18,8)
        line(3,12,8,18,5)
        poly(2,9,11,4,15,4,21,8,18)
        line(3,8,12,5,18)
        dot(4,6,4)
    elif j=='elementalist':
        if not right:
            poly(2,3,9,5,11,5,7,10,1,9,6,11,9,14,6,14,12,11,15,6,15,3,12)
            poly(3,5,11,7,12,8,7,11,12,13,10,11,14,7,14)
            poly(4,8,14,9,11,11,14)
            line(3,16,8,18,6,18,5)
        else:
            for pts in [(2,2,10,5,13,13,5,10),(12,10,16,3,18,8,17,11),(10,12,3,16,8,18,11,17)]:
                poly(6,*pts)
                poly(7,*pts[:6])
                line(8,*pts[:2],*pts[4:6])
    elif j=='chronomancer':
        if right and not bottom:
            for x,y,r in [(6,5,2),(14,8,1),(10,14,2),(19,10,2),(10,20,2),(12,2,1),(3,12,1)]:
                box(2,x-r,y-r,x+r,y+r)
                line(4,x-r,y-r,x+r,y-r)
                dot(7,x,y)
        else:
            for r,c in [(7,2),(6,3),(5,1),(3,2)]:
                pen.arc((16-r,16-r,16+r,16+r),180,270,c)
            line(3,5,5,11,11)
            line(4,9,12,12,9)
            disk(2,6,6,2)
            dot(5,6,6)
            line(4,12,12,14,14)
    elif j=='priest':
        pen.pieslice((7,7,27,27),180,270,3)
        pen.pieslice((13,13,21,21),180,270,255)
        for r,c in [(10,2),(9,3),(8,5),(7,5),(6,3),(5,2)]:
            pen.arc((17-r,17-r,17+r,17+r),180,270,c)
        poly(3,9,4,10,8,14,9,10,10,9,14,8,10,4,9,8,8)
        disk(5,9,9,1)
    elif j=='summoner':
        for x,y in ((4,9),(6,5),(11,4)):
            disk(2,x,y,2)
            disk(3,x,y,1)
        disk(1,11,11,4)
        for x,y in ((10,10),(13,10),(10,13)):
            disk(2,x,y,2)
            disk(3,x,y,1)
        disk(3,11,11,2)
        line(3,10,10,12,10)
        line(3,10,10,10,12)
        dot(5,9,9)
    elif j=='engineer':
        gear(8,8)
        box(2,15,9,22,11)
        box(2,9,15,11,22)
        for x,y in ((19,10),(10,19)):
            box(1,x-2,y-2,x+2,y+2)
            disk(3,x,y,2)
            disk(6,x,y,1)
            dot(5,x,y-1)
            dot(7,x,y)

def crest(j):
    if j=='knight':
        poly(2,68,4,75,1,83,4,82,10,79,13,75,15,71,13,68,9)
        line(5,68,4,75,1,82,4)
        poly(6,70,5,75,3,81,5,80,10,75,13,70,9)
        poly(7,70,5,75,3,75,13,70,9)
        line(8,71,6,74,5)
        line(3,75,4,75,12)
    elif j=='gladiator':
        poly(2,68,10,68,6,73,2,82,1,88,4,91,9,86,7,87,10,81,7,77,8,76,11)
        poly(3,69,7,74,3,82,2,87,4,89,7,84,5,85,8,80,5,76,6,74,9)
        line(4,70,6,75,3,81,2)
        line(1,76,8,78,5)
        line(1,72,8,72,6)
        poly(6,66,11,69,8,76,9,79,12,74,13)
        line(7,67,10,70,8,76,10)
    elif j=='assassin':
        poly(2,65,7,72,9,75,4,78,9,85,7,75,14)
        line(3,66,7,72,10,75,6,78,10,84,7)
        line(4,75,8,75,12)
    elif j=='blood_knight':
        poly(6,75,2,80,9,79,13,75,15,71,13,70,9)
        poly(2,76,6,79,10,78,13,74,14)
        line(3,72,10,75,5)
        line(5,72,10,72,11)
    elif j=='brawler':
        for x in (68,72,76):
            poly(7,x,7,x+3,7,x+6,13,x+3,13)
            line(5,x,7,x+2,7,x+5,12)
            line(6,x,8,x+2,13)
    elif j=='destroyer':
        poly(2,65,8,69,5,75,5,77,3,82,4,86,8,84,12,79,13,76,15,71,12,66,12)
        line(6,66,8,69,6,75,6,78,4,81,5)
        line(7,76,5,74,8,77,10,75,14)
        line(4,73,8,77,10,80,8,83,9)
        dot(5,77,10)
    elif j=='lancer':
        poly(2,70,3,76,2,82,4,89,4,85,7,89,10,82,10,76,8,70,10)
        line(3,71,4,76,3,82,5,87,5)
        poly(3,71,5,75,4,75,7,71,9)
        line(6,68,3,68,13)
        line(7,69,3,69,13)
        disk(7,68,2,1)
    elif j=='captain':
        disk(0,75,8,5)
        for dx,dy in [(7,0),(0,7),(5,5),(-5,5)]:
            line(6,75-dx,8-dy,75+dx,8+dy)
            for s in (-1,1): dot(8,75+s*dx,8+s*dy)
        pen.ellipse((70,3,80,13),outline=7,width=1)
        pen.arc((70,3,80,13),150,300,8)
        disk(5,75,8,2)
        disk(7,75,8,1)
    elif j=='marksman':
        poly(6,75,1,83,14,75,11,67,14)
        poly(4,75,1,75,10,67,14)
        line(8,75,2,75,10)
        line(7,76,5,80,11)
    elif j=='elementalist':
        poly(4,76,1,83,1,77,7,81,7,70,15,74,9,69,9)
        line(8,70,9,76,1,82,1)
        line(8,72,13,78,8)
    elif j=='chronomancer':
        disk(2,75,8,7)
        disk(3,75,8,6)
        disk(4,75,8,5)
        for x,y in ((70,8),(80,8),(75,3),(75,13)): dot(1,x,y)
        line(0,72,6,75,9,78,5)
        dot(6,75,8)
    elif j=='priest':
        for dx,dy in ((0,-7),(6,-6),(-6,-6),(10,0),(-10,0),(6,5),(-6,5)):
            line(3,75,8,75+dx,8+dy)
            dot(5,75+dx,8+dy)
        disk(1,75,8,5)
        disk(3,75,8,4)
        disk(5,75,8,3)
        dot(4,75,10)
    elif j=='summoner':
        poly(7,65,6,72,9,75,13,79,9,85,6,82,11,75,15,68,11)
        poly(0,75,1,82,8,75,15,68,8)
        poly(2,75,2,80,8,75,14,70,8)
        poly(3,75,2,80,8,70,8)
        poly(4,75,2,75,12,70,8)
        line(5,72,7,75,3)
        dot(5,75,8)
    elif j=='engineer':
        disk(1,75,9,7)
        disk(3,75,9,6)
        disk(0,75,9,5)
        pen.arc((71,5,79,13),180,330,8)
        line(4,75,10,78,6)
        disk(3,75,10,1)

def stamp(im,x,y,w,h,draw,flip=False,up=False,bevel=False):
    global pen
    layer=Image.new('L',(w,h),255)
    pen=ImageDraw.Draw(layer)
    draw()
    if flip: layer=layer.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
    if up: layer=layer.transpose(Image.Transpose.FLIP_TOP_BOTTOM)
    mask=layer.point([255]*255+[0])
    # Four-connected outline leaves diagonal tips sharp.
    rim=mask.filter(ImageFilter.MaxFilter(3))
    for v in range(h):
        for u in range(w):
            if not rim.getpixel((u,v)): continue
            def inside(a,b):
                return 0<=a<w and 0<=b<h and mask.getpixel((a,b))
            c=layer.getpixel((u,v))
            if c==255:
                if not any(inside(u+i,v+k) for i,k in ((0,1),(0,-1),(1,0),(-1,0))): continue
                if im.getpixel((x+u,y+v)) not in (0,255) and not any(inside(u+i,v+k) for i,k in ((1,1),(-1,-1),(1,-1),(-1,1))): continue
                c=0
            elif bevel and c in (2,3):
                if not inside(u-1,v) or not inside(u,v-1): c+=1
                elif not inside(u+1,v) or not inside(u,v+1): c-=1
            im.putpixel((x+u,y+v),c)

def render(j,colors):
    im=Image.new('L',(152,264),255)
    for t in range(8,256):
        for side in (0,1):
            for d,c in enumerate(strip(j,t%8,not side,side)):
                im.putpixel((143-d if side else 8+d,t),c)
            if t<144:
                for d,c in enumerate(strip(j,t%8,not side,t>=76)):
                    im.putpixel((t,255-d if side else 8+d),c)
    for right in (False,True):
        for bottom in (False,True):
            x,y=124*right,236*bottom
            cut=17 if j=='priest' else 18 if j=='chronomancer' and right and not bottom else 11 if j=='destroyer' and right and not bottom else 0
            if cut:
                u,v=152-cut if right else 0,264-cut if bottom else 0
                im.paste(255,(u,v,u+cut,v+cut))
            stamp(im,x,y,28,28,lambda:corner(j,right,bottom),right,bottom,j in ('engineer','knight','destroyer'))
    stamp(im,0,0,152,17,lambda:crest(j))
    if j=="elementalist":
        def spark():
            poly(4,71,6,75,2,80,6,75,10)
            poly(7,75,2,80,6,75,10)
            line(8,75,3,75,8)
        stamp(im,0,247,152,17,spark)
    rgba=Image.new('RGBA',im.size)
    lut=[(*bytes.fromhex(c),255) for c in colors]+[(0,0,0,0)]*(256-len(colors))
    rgba.putdata([lut[i] for i in im.tobytes()])
    return rgba

def verify(im):
    assert im.size==(152,264) and im.mode=='RGBA'
    assert 6<=len(im.getcolors())-1<=9
    for y in range(264):
        for x in range(152):
            p=im.getpixel((x,y))
            assert p[3] in (0,255)
            u,v=min(x,151-x),min(y,263-y)
            corner=u<28 and v<28
            ornament=54<=x<=97 and (y<=16 or y>=248)
            edge=8<=min(u,v)<=12
            if p[3]:
                assert edge or (corner and min(u,v)<=16) or ornament,(x,y)
            if not corner and not ornament:
                assert bool(p[3])==edge,(x,y)
                if 36<=y<236 and 8<=u<=12:
                    assert p==im.getpixel((x,y-8))
                if (36<=x<54 or 106<=x<124) and 8<=v<=12:
                    assert p==im.getpixel((x-8,y))

def main():
    sheet=Image.new('RGB',(152*7,264*2),'#141820')
    for i,row in enumerate(palettes):
        j,*colors=row.split()
        path=art/f'frame_{j}.png'
        print(j,flush=True)
        frame=render(j,colors)
        verify(frame)
        frame.save(path)
        with Image.open(path) as saved: verify(saved)
        portrait=Image.open(art/f'job_{j}.png').convert('RGBA')
        assert portrait.size==(116,92)
        x,y=152*(i%7),264*(i//7)
        sheet.paste(portrait,(x+18,y+18),portrait)
        sheet.paste(frame,(x,y),frame)
    sheet.resize((3192,1584),Image.Resampling.NEAREST).save(src/'frames_sheet.png')

if __name__=='__main__':
    main()

