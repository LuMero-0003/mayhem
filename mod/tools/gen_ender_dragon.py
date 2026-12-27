"""엔더 드래곤 생성기. --preview로 자세와 단계별 시트를 함께 그린다."""
import argparse
import math
import struct
import zlib
from pathlib import Path

MOD = Path(__file__).resolve().parents[1]
PARTS = {}
BOXES = []
SIZES = {}


def part(name, parent, pivot, rot=(0, 0, 0), mask=7):
    PARTS[name] = (parent, pivot, tuple(map(math.radians, rot)), mask)
    return name


def box(p, key, x, y, z, w, h, d):
    # 같은 키만 UV를 공유한다. 위치는 회전 전 절대 좌표다.
    assert SIZES.setdefault(key, (w, h, d)) == (w, h, d)
    BOXES.append((p, key, (x, y, z)))


# 상자 중심과 회전축은 모두 회전 전 좌표다.
def block(p,k,x,y,z,w,h,d,rot=None):
    if rot:
        p = part('mount_'+str(len(BOXES)),p,(x,y,z),rot)
    box(p,k,x-w/2,y-h/2,z-d/2,w,h,d)


body = part('body',None,(0,-12,0))
# 가슴은 깊고 허리로 갈수록 가늘게
block(body,'hide',0,-17,-8,20,23,25)
block(body,'waist',0,-19,11,16,17,17)
block(body,'rump',0,-19,20,17,17,12)
block(body,'belly',0,-7,-5,15,10,26)
closed = part('breast',body,(0,-12,-19),mask=1)
block(closed,'bib',0,-10,-19,17,21,10,(-14,0,0))
split = part('split',body,(0,-14,-20),mask=6)
block(split,'rift',0,-10,-23,13,27,10)
block(split,'gemHeart',0,-6,-30,5,21,6,(-10,0,-9))
for s in (-1,1):
    block(split,'gemFlare',4.2*s,-4,-30.3,3,11,4,(6,0,18*s))
    block(split,'rib',7.5*s,-9,-27,3,24,6,(0,0,19*s))
    block(body,'guard',12*s,-23,-13,9,11,14,(10,0,14*s))
    block(body,'pauldron',12.6*s,-26.5,-13,11,6,16,(12,0,19*s))
    block(body,'crest',10.6*s,-30,-14,5,7,12,(25,0,10*s))
    block(body,'gemBud',6*s,-35,-5,4,12,5,(-10,0,12*s))

for i,(z,y,w,h) in enumerate([(-16,-30,17,13),(-6,-32,18,22),(5,-31,17,15),
                               (15,-29,15,12),(24,-25,13,9)]):
    block(body,'saddle'+str(i),0,y+2,z,w,7,12,(9,0,0))
    block(body,'gemSpine'+str(i),0,y+2-h/2,z,6,h,6,(-10,0,0))

# 목을 앞으로 숙인 각도. 머리는 근접 공격이 닿는 높이에 둔다(DragonRig.NECK)
NECK = 18
for suffix in ('','2'):
    n = part('neck'+suffix,body,(0,-26,-18),(NECK,0,0),6 if suffix else 7)
    h = part('head'+suffix,n,(0,-26,-48),(-NECK,0,0))
    j = part('jaw'+suffix,h,(0,-18,-48))
    # 갈라진 목은 안쪽을 좁혀 공통 뿌리에 연결한다.
    block(n,'sinew',0,-26,-36,11,13,26)
    if not suffix:
        mail = part('gorget',n,(0,-19,-37),mask=1)
        block(mail,'throat',0,-20,-36,9,8,26)
    torn = part('torn'+suffix,n,(0,-19,-37),mask=6)
    block(torn,'throatSplit',-2.6 if suffix else 2.6,-20,-38,6,7,21)
    block(n,'rootScar',-2.1 if suffix else 2.1,-26,-24,9,12,16)
    if not suffix:
        collar = part('collar',n,(0,-26,-23),mask=1)
        block(collar,'collarPlate',0,-26,-23,15,16,13)
        block(collar,'gemNeck',0,-38,-25,5,11,5,(30,0,0))
    block(n,'nape',0,-31.8,-34,13,5,10)
    block(n,'ridge',0,-31.6,-43,12,4,9)
    if not suffix:
        block(n,'gemPin',0,-35,-43,3,7,3,(35,0,0))
    block(n,'gemBurr',0,-37,-35,4,9,4,(32,0,0))
    block(h,'skull',0,-23,-55,17,11,19)
    block(h,'eye'+suffix,0,-22,-65,15,6,7)
    block(h,'helm',0,-29,-51,16,5,8,(12,0,0))
    block(h,'crown',0,-28,-60,15,5,17)
    block(h,'nose',0,-19.65,-71.8,11,4,11)
    block(h,'bridge',0,-26,-68,10,4,8)
    block(j,'mandible',0,-15.6,-61,10,4,30)
    block(j,'mouth',0,-17.6,-62,9,2,26)
    # 입을 벌려도 머리와 이어져 보이게: 목구멍과 턱관절, 입천장
    block(j,'gullet',0,-19.5,-51,9,7,9)
    block(h,'palate',0,-17.9,-66,9,2,18)
    for s in (-1,1):
        block(h,'brow',7*s,-26,-64,6,5,16,(0,12*s,-12*s))
        block(h,'cheek',8*s,-22,-55,4,8,12,(0,0,9*s))
        block(j,'hinge',7.4*s,-17.5,-50,3,7,9)
        block(h,'fang',5.3*s,-16.9,-71.6,2,5,3)
        block(j,'teeth',5*s,-15.8,-66,2,3,15)
        block(j,'fang',4.2*s,-15.9,-75.3,2,5,3)
        if suffix:
            block(h,'boneBase',9*s,-30,-58,4,4,14,(36,17*s,0))
            block(h,'boneTurn',11*s,-35,-49,4,4,9,(-8,-8*s,0))
            block(h,'boneTip',9*s,-36,-42,3,3,9,(26,-28*s,0))

# 꼬리는 다섯 마디(DragonRig.TAIL). 마디마다 굽으므로 비늘 두 줄이 겹치게 이어진다
tip = body
for i,(name,rx,w) in enumerate([('tail',-20,13),('tail2',-4,11),('tail3',6,10),('tail4',9,9),('tail_tip',6,8)]):
    base = 22+15*i
    tip = part(name,tip,(0,-20,base),(rx,0,0))
    block(tip,'coil'+str(i),0,-20,base+4,w,w,12)
    if i<4:
        block(tip,'link'+str(i),0,-20,base+11.5,w-1,w-1,11)
    block(tip,'gemScale'+str(i),0,-20-w/2,base+4,4,5,6,(-16,0,0))
block(tip,'cuff',0,-20,91,10,10,5)
block(tip,'gemClub',0,-20,97,11,11,11)
block(tip,'gemCross',0,-20,96.8,19,6,6)
block(tip,'gemSpike',0,-20,97,6,19,6)
block(tip,'gemEnd',0,-20,102,7,7,6)

# 머리가 갈라지는 장면(DragonRig.split): 가운데 빛나는 선, 좌우 반쪽, 반쪽에서 돋는 새 살. 평소에는 뼈대가 숨긴다.
seam = part('seam_head','head',(0,-24,-78))
block(seam,'seamSkull',0,-24.2,-56,1,15,22)
block(seam,'seamSnout',0,-22.8,-71.5,1,11,14)
block(part('seam_jaw','jaw',(0,-16,-77)),'seamJaw',0,-15.6,-61.5,1,6,31)
block(part('seam_neck','neck',(0,-26,-49)),'seamNeck',0,-25.4,-33.5,1,20,31)
HALVES = {}


def halve(side,sign):
    """목·머리·턱을 x=0에서 자른 반쪽(half)과, 그 반쪽에서 자라는 나머지(fresh)"""
    joints = {'neck':'','head':'_head','jaw':'_jaw'}
    for kind,keep in (('half',sign),('fresh',-sign)):
        made = {}
        for name,(parent,pivot,rot,mask) in list(PARTS.items()):
            top = name
            while top and top not in joints:
                top = PARTS[top][0]
            if not top or mask==6 or name.startswith(('seam','half','fresh')):
                continue
            if name in joints:
                if kind=='half':
                    up = 'body' if name=='neck' else made[parent]
                    made[name] = part('half_'+side+joints[name],up,pivot,tuple(map(math.degrees,rot)))
                else:
                    made[name] = part('fresh_'+side+joints[name],'half_'+side+joints[name],pivot)
            elif rot==(0,0,0) and mask==1:
                made[name] = made[parent]
            elif pivot[0]*keep>=0:
                made[name] = part(kind+'_'+side+'_'+name,made[parent],pivot,tuple(map(math.degrees,rot)))
        for p,key,(x,y,z) in list(BOXES):
            if p not in made or p.startswith(('half','fresh')) or key=='rootScar':
                continue
            w,h,d = SIZES[key]
            if abs(x+w/2)<.01:
                # 왼쪽(+x)이 한 픽셀 넓다
                a = (w+1)//2 if keep>0 else w//2
                new = kind[0]+('+' if keep>0 else '-')+key
                HALVES[new] = key
                box(made[p],new,x+(w-a if keep>0 else 0),y,z,a,h,d)
            elif (x+w/2)*keep>0:
                new = key if kind=='half' else 'f*'+key
                if kind!='half':
                    HALVES[new] = key
                box(made[p],new,x,y,z,w,h,d)


halve('l',1)
halve('r',-1)

# 날개 배율. 손목(45)이 정확히 57에 온다(DragonRig와 같게)
W = 46/34
def wx(v): return 11+(v-11)*W
def wz(v): return -8+(v+8)*W
SPREAD = {'wing_left': (-30,12,-8), 'wing_left_tip': (-6,0,12)}
for side,s in [('left',1),('right',-1)]:
    wing = part('wing_'+side,body,(11*s,-31,-8),(-69,-43*s,-26*s))
    wrist = part(wing+'_tip',wing,(57*s,-31,-8),(3,-31*s,-22*s))
    block(wing,'spar',wx(28)*s,-31,-8,50,6,6)
    block(wing,'wrist',57*s,-31,-8,8,8,8)
    block(wing,'socket',15*s,-31.3,-1,9,4,18)
    block(wing,'webBase'+side,23.5*s,-31.1,wz(1.1),20,1,24)
    block(wing,'webIn'+side,wx(36)*s,-31,wz(8),24,1,43)
    block(wrist,'webOut'+side,wx(58.15)*s,-31.15,wz(10.1),35,1,49)
    block(wrist,'rim',wx(58)*s,-31.2,wz(-3),39,5,5,(0,-22*s,0))
    block(wing,'strut',wx(41)*s,-30.7,wz(8),4,4,46,(0,12*s,0))
    block(wrist,'finger',57*s,-31,wz(10),5,5,54)
    block(wrist,'spur',wx(56)*s,-31,wz(4),4,4,42,(0,44*s,0))
    for end,z,x in [('front',-12,9),('back',16,10)]:
        front = end=='front'
        label = end+'_'+side
        knee = -17 if front else 14
        leg = part('leg_'+label,body,(x*s,-12,z))
        shin = part('shin_'+label,leg,(15*s,5,knee))
        block(leg,'haunch',12.5*s,-6,z,10,22,12,(-16 if front else -9,0,-19*s))
        block(leg,'amethyst',15*s,2,knee,11,11,12,(-19,0,-13*s))
        if not front:
            block(leg,'hipStone',14*s,-11,17,6,10,10,(30,0,24*s))
        ankle = -24 if front else 21
        block(shin,'shin',16*s,12,(ankle+knee)/2,8,18,8,(-26 if front else 26,0,0))
        block(shin,'greave' if front else 'heelStone',16*s,12,ankle-2,9,7,8,(-20,0,0))
        block(shin,'paw',16*s,20,ankle-2.15,12,8,13)
        for i in (-1,0,1):
            block(shin,'toe',16*s+i*3.8,18.8,ankle-7.2,3,7,7)
            block(shin,'claw',16*s+i*3.9,21.5,ankle-13.3+(i!=0),3,5,7)
# 전개도의 빈 모서리에도 작은 부품을 넣는다.
def pack(order):
    rows = [0]*512
    uv = {}
    for key,(w,h,d) in order:
        width = 2*(w+d)
        for y in range(513-d-h):
            above = below = 0
            for row in rows[y:y+d]:
                above |= row
            for row in rows[y+d:y+d+h]:
                below |= row
            x = 0
            while x+width <= 512:
                cap = ((1<<(2*w))-1) << (x+d)
                strip = ((1<<width)-1) << x
                if not (above & cap or below & strip):
                    uv[key] = x,y
                    for j in range(y,y+d+h):
                        rows[j] |= cap if j<y+d else strip
                    break
                hit = (above & cap) >> d | (below & strip)
                x = hit.bit_length()
            if key in uv:
                break
        if key not in uv:
            return None
    return uv


def faces(key):
    w,h,d = SIZES[key]
    x,y = UV[key]
    # 원점, 가로축 끝, 세로축 끝 (정규화한 상자 좌표)
    yield 'T',x+d,y,w,d, (0,0,1),(1,0,1),(0,0,0)
    yield 'D',x+d+w,y,w,d, (0,1,1),(1,1,1),(0,1,0)
    yield 'L',x,y+d,d,h, (0,0,1),(0,0,0),(0,1,1)
    yield 'F',x+d,y+d,w,h, (0,0,0),(1,0,0),(0,1,0)
    yield 'R',x+d+w,y+d,d,h, (1,0,0),(1,0,1),(1,1,0)
    yield 'B',x+2*d+w,y+d,w,h, (1,0,1),(0,0,1),(1,1,1)


def sub(a,b):
    return tuple(x-y for x,y in zip(a,b))


def java():
    def fmt(values):
        return ', '.join((f'{x:.8f}'.rstrip('0').rstrip('.') or '0')+'F' for x in values)
    lines = ['// gen_ender_dragon.py 자동 생성', 'package com.mayhem.client.raid;', '']
    for cls in ['PartPose','builders.CubeListBuilder','builders.LayerDefinition',
                'builders.MeshDefinition','builders.PartDefinition']:
        lines.append('import net.minecraft.client.model.geom.'+cls+';')
    lines += ['', 'final class EnderDragonGeometry {',
              '    static final java.util.Map<String, Integer> STAGES = java.util.Map.ofEntries(']
    paths = {}
    entries = []
    body = ['    static LayerDefinition create() {','        MeshDefinition mesh = new MeshDefinition();',
            '        PartDefinition root = mesh.getRoot();']
    for name,(parent,pos,rot,mask) in PARTS.items():
        paths[name] = paths[parent]+'/'+name if parent else name
        if mask!=7:
            entries.append(f'        java.util.Map.entry("{paths[name]}", {mask})')
        offset = sub(pos,PARTS[parent][1]) if parent else pos
        body.append(f'        PartDefinition {name} = {parent or "root"}.addOrReplaceChild("{name}", CubeListBuilder.create()')
        for p,key,origin in BOXES:
            if p==name:
                u,v = UV[key]
                body.append(f'                .texOffs({u}, {v}).addBox({fmt(sub(origin,pos)+SIZES[key])})')
        body[-1] += ','
        body.append(f'                PartPose.offsetAndRotation({fmt(offset+rot)}));')
    lines += [',\n'.join(entries)+');','']+body+['        return LayerDefinition.create(mesh, 512, 512);','    }','}']
    code = '\n'.join(lines)+'\n'
    assert code.count('(')==code.count(')') and code.count('{')==code.count('}')
    path = MOD/'src/client/java/com/mayhem/client/raid/EnderDragonGeometry.java'
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_bytes(code.encode())
def png(path,w,h,pixels):
    def chunk(tag,data):
        return struct.pack('>I',len(data))+tag+data+struct.pack('>I',zlib.crc32(tag+data))
    raw = b''.join(b'\0'+bytes(pixels[i:i+w*4]) for i in range(0,len(pixels),w*4))
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_bytes(b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',w,h,8,6,0,0,0))
                     +chunk(b'IDAT',zlib.compress(raw,9))+chunk(b'IEND',b''))
    assert struct.unpack('>II',path.read_bytes()[16:24])==(w,h)


def palette(s):
    return [tuple(bytes.fromhex(c)) for c in s.split()]


UV = pack(sorted(SIZES.items(),key=lambda item:-sum(item[1])))
assert UV
print(len(BOXES),'boxes',len(PARTS),'parts',SPREAD)

rock = palette('171320 251d2c 34283b 443549 57445d 765f7a')
ash = palette('271e26 403338 584647 70595a 886f6a a78d83')
bone = palette('493843 765e60 a78e86 cbb3a6 e9d6c9 fff3e4')
violet = palette('24132d 3c1c48 582660 75337e 984399 c975cc')
silk = palette('24192f 331f40 472653 612d6c 7a3682 974597')
fire = palette('75118e ac13ce d923f1 f94cff ff91ff ffd1ff fffaff')
gems = [palette('560d71 81149f aa14d2 d422f6 eb45ff ff77ff ffbaff fff0ff'),
        palette('98129e c920d4 f437f8 ff66fa ff97ff ffc6ff fff0ff ffffff')]


def blend(pal,val):
    # 색 사이를 부드럽게 잇는다
    val = max(0,min(len(pal)-1,val))
    a = int(val)
    b = min(len(pal)-1,a+1)
    return tuple(round(p+(q-p)*(val-a)) for p,q in zip(pal[a],pal[b]))


def pixel(k,f,x,y,w,h,stage):
    if k in HALVES:
        base = HALVES[k]
        fresh,sign = k[0]=='f',k[1]
        if (sign,f) in (('+','L'),('-','R')):
            # 잘린 면은 안에서 빛난다
            edge = min(x,y,w-1-x,h-1-y)
            return fire[min(5,1+edge)],1
        full = SIZES[base][0]
        if f in 'TDFB' and sign in '+-':
            x += full-w if (sign=='+')!=(f=='B') else 0
            w = full
        rgb,layer = pixel(base,f,x,y,w,h,stage)
        if fresh and rgb:
            # 새 살: 보랏빛 속살에 빛나는 핏줄
            if (x*2+y*3+(x*y)//5)%11==0:
                return fire[2],1
            return blend(violet,1.6+2.6*sum(rgb)/765+(.5 if y==0 else 0)),0
        return rgb,layer
    if k.startswith('seam'):
        return fire[2 if f in 'TDFB' else 1],1
    top = f=='T'
    t = min(x,w-1-x)
    # 0 외피, 1 고정광, 2 맥동광
    if k.startswith('web'):
        if f not in 'TD':
            return None,0
        outer = 'Out' in k
        a = x if k.endswith('left') else w-1-x
        b = h-1-y
        # 무늬는 원래 크기의 칸으로 센다
        a,b = int(a/W),int(b/W)
        if outer:
            start = round(a*.4)
            end = 35-(a//4)*3
            line = 17 if a<8 else 11 if a<16 else 14
            lit = b in (line,line+1) or a in (7,8) and 11<=b<=18 or a in (15,16) and 11<=b<=15
        else:
            start = 0
            a += 0 if "Base" in k else 14
            end = 20+(a//5)*2
            line = 12 if a<7 else 9 if a<17 else 13 if a<25 else 17
            lit = b in (line,line+1) or (a in (6,7) and 9<=b<=13 or
                    a in (16,17) and 9<=b<=14 or a in (24,25) and 13<=b<=18)
        if stage:
            end -= (0,3,1,8,2,0,5,3)[a//3%8]
            if (19<=a<=23 and 16<=b<=21 or 11<=a<=15 and 16<=b<=21 or 19<=a<=22 and 7<=b<=10 or
                    4<=a<=7 and 21<=b<=24):
                return None,0
        if b<start or b>end:
            return None,0
        if lit:
            return fire[2+stage+(b==line)],1
        return silk[0] if b==end else blend(silk,1+3.5*(b-start)/max(1,end-start)),0
    if k.startswith('gem'):
        # 사면 경계와 내부 광맥
        i,j = x,y
        if w>h and not top:
            i,j,w,h = y,x,h,w
        # 밝은 면과 어두운 면, 모서리 한 줄만
        level = 4.2-2.2*j/max(1,h-1) if i<w//2 else 2.8-1.8*j/max(1,h-1)
        if top:
            # 위에서 봐도 덩어리가 구분되게 비스듬히 두 색
            level = 4.5 if x+y<(w+h)//2 else 3.3
        elif j==0 or i==w//2-1:
            level += 1.4
        elif f in 'LR':
            level -= .6
        if f=='D':
            level = 1
        return blend(gems[stage],level+stage*.5),2
    if k.startswith('eye'):
        a = x if f=='R' else w-1-x
        if y in (2,3,4) and (f=='F' and 0<=t<=3 and (y!=4 or t<3)
                              or f in 'LR' and a<3):
            return fire[6 if k=='eye2' else 3+(y==3)+(t==1)],1
        return rock[0],0
    if k=='rift' or stage and k in ('rootScar','throatSplit'):
        a = abs(t-w//2+1)
        if a<=1:
            return fire[4-a],1
        return blend(violet,3.5-a*.8),0
    seam = False
    if top and (k.startswith(('saddle','coil','link')) or k in ('ridge','nape','crown','helm','collarPlate','bridge')):
        if k.startswith(('saddle','coil','link')):
            row = h//2+int(t*.44)-2
            seam = row<=y<row+2
        else:
            seam = t>=w//2-1
    if k=='socket' and top and y in (4,5):
        return fire[2+stage],1
    if k=='bib' and f=='F' and t==w//2-(y//4)%2 and y<18:
        return fire[1],1
    if f in 'FB' and k in ('ridge','nape','collarPlate','helm','crown'):
        seam = t>=w//2-1 and y<4
    if seam:
        return fire[2+stage],1
    pal = rock
    if k in ('bib','belly','throat','rib','mandible'):
        pal = ash
    if k.startswith('bone') or k in ('claw','fang','teeth'):
        pal = bone
    if k in ('amethyst','heelStone','hipStone'):
        pal = violet
    # 큰 면은 단색에 가깝게: 위에서 아래로 살짝 어두워지고 넓은 판 하나씩만 구분한다
    val = 3.2 if top else 3-.9*y/max(1,h-1)
    if w>=12 and h>=8 and (x*2//w+y*2//h)%2:
        val -= .25
    if k in ('sinew','hide','waist','rump','skull','shin','haunch','hinge'):
        val -= .7
    if k in ('mouth','gullet','palate'):
        return blend(violet,.3+.5*top),0
    if pal==bone:
        val += 1.3
    if pal==violet:
        val += .6
    if k=='teeth' and x%3==0:
        val -= 1.6
    if k in ('throat','bib','belly') and f in 'LRF':
        val += .7*(y%6==0)-1.1*(y%6==5)
    if k=='nose' and f=='T' and t==1 and y>=h-3:
        val = 0
    # 테두리: 위는 밝게, 아래는 어둡게
    if min(w,h)>=4:
        if y==0:
            val += 1
        elif y==h-1:
            val -= .8
    if f=='D':
        val -= 1.4
    return blend(pal,val),0


def texture(stage):
    layers = [bytearray(512*512*4) for _ in range(3)]
    used = set()
    for key in SIZES:
        for f,u,v,w,h,*_ in faces(key):
            for y in range(h):
                for x in range(w):
                    i = ((v+y)*512+u+x)*4
                    assert 0<=u+x<512 and 0<=v+y<512 and i not in used
                    used.add(i)
                    rgb,layer = pixel(key,f,x,y,w,h,stage)
                    if rgb:
                        color = bytes((*rgb,255))
                        layers[0][i:i+4] = layers[layer][i:i+4] = color
    folder = MOD/'src/main/resources/assets/mayhem/textures/entity/boss'
    for label,data in zip(('', 'glow_', 'core_'),layers):
        png(folder/f'ender_dragon_{label}{stage}.png',512,512,data)
    return layers

def rotate(pt,angles):
    x,y,z = pt
    for axis,angle in enumerate(angles):
        c,s = math.cos(angle),math.sin(angle)
        if axis==0:
            y,z = y*c-z*s,y*s+z*c
        elif axis==1:
            x,z = x*c+z*s,z*c-x*s
        else:
            x,y = x*c-y*s,x*s+y*c
    return x,y,z



def visible(p,stage):
    while p:
        if not PARTS[p][3] & (1<<stage):
            return False
        p = PARTS[p][0]
    return True


def world(pt,p,pose):
    while p:
        parent,pivot,rot,_ = PARTS[p]
        if p in pose:
            rot = tuple(map(math.radians,pose[p]))
        pt = tuple(a+b for a,b in zip(pivot,rotate(sub(pt,pivot),rot)))
        p = parent
    return pt[0],pt[1]+pose.get('drop',0),pt[2]


def angles(stage,mode):
    pose = {'neck':(NECK,-35,0),'neck2':(NECK,35,0)} if stage else {}
    if mode in ('open','half'):
        blend = 1 if mode=='open' else .5
        for k,target in SPREAD.items():
            a,b,c = [math.degrees(r)*(1-blend)+v*blend for r,v in zip(PARTS[k][2],target)]
            pose[k] = a,b,c
            pose[k.replace('left','right')] = a,-b,-c
    if mode=='strike':
        pose.update(leg_front_left=(-90,0,0),shin_front_left=(40,0,0))
    if mode=='roar':
        pose.update(neck=(-11,pose.get('neck',(0,0,0))[1],0),neck2=(-11,35,0),head=(-9,0,0),head2=(-9,0,0),jaw=(32,0,0),jaw2=(32,0,0))
    if mode=='down':
        pose.update(drop=16,neck=(30,0,0),head=(-30,0,0))
        for k in PARTS:
            if k.startswith('leg_'):
                # 무릎 높이를 5로 맞추고 발바닥은 수평으로 둔다.
                dz = -5 if 'front' in k else -2
                angle = math.degrees(math.acos(1/math.hypot(17,dz)))
                bend = (-angle if 'front' in k else angle)-math.degrees(math.atan2(dz,17))
                pose[k] = (bend,0,0)
                pose[k.replace('leg_', 'shin_')] = (-bend,0,0)
    return pose

def render(stage,tex,az,el,size,pose):
    # 직교 투영 후 각 면의 역행렬로 가장 가까운 픽셀을 읽는다.
    yaw = math.radians(az)
    pitch = math.radians(el)
    polys = []
    corners = []
    for p,key,pos in BOXES:
        if not visible(p,stage):
            continue
        def project(corner):
            pt = world(tuple(a+b*c for a,b,c in zip(pos,SIZES[key],corner)),p,pose)
            return rotate(rotate(pt,(0,yaw,0)),(pitch,0,0))
        for face,u,v,w,h,o,i,j in faces(key):
            a,b,c = map(project,(o,i,j))
            dx,dy,dz = sub(b,a)
            ex,ey,ez = sub(c,a)
            det = dx*ey-dy*ex
            if det*(-1 if face=='D' else 1) <= .00001:
                continue
            vertices = [a,b,c,(b[0]+ex,b[1]+ey,b[2]+ez)]
            corners.extend(vertices)
            polys.append((vertices,det,u,v,w,h))
    xs,ys,_ = zip(*corners)
    scale = size/max(92,max(xs)-min(xs)+18,max(ys)-min(ys)+12)
    ox = (size-scale*(min(xs)+max(xs)-8))/2
    oy = (size-scale*(min(ys)+max(ys)))/2
    tex,glow,core = tex
    out = bytearray(bytes((226,217,174,255))*size*size)
    depth = [1e5]*(size*size)
    for verts,det,u,v,w,h in polys:
        a,b,c,_ = verts
        dx,dy,dz = sub(b,a)
        ex,ey,ez = sub(c,a)
        nx,ny,nz = ((dz*ey-dy*ez),(dx*ez-dz*ex),-det)
        light = .66+.43*max(0,(-.36*nx-.75*ny-.55*nz)*(1 if det>0 else -1)/(w*h))
        x0,y0 = a[0]*scale+ox,a[1]*scale+oy
        xs,ys,_ = zip(*verts)
        for y in range(max(0,int(min(ys)*scale+oy)),min(size,int(max(ys)*scale+oy)+1)):
            yy = (y+.5-y0)/(det*scale)
            for x in range(max(0,int(min(xs)*scale+ox)),min(size,int(max(xs)*scale+ox)+1)):
                xx = (x+.5-x0)/(det*scale)
                s,t = xx*ey-yy*ex,yy*dx-xx*dy
                if 0<=s<1 and 0<=t<1:
                    z = a[2]+s*dz+t*ez
                    k = y*size+x
                    if z>=depth[k]:
                        continue
                    idx = ((v+int(t*h))*512+u+int(s*w))*4
                    if not tex[idx+3]:
                        continue
                    depth[k] = z
                    factor = 1 if glow[idx+3] or core[idx+3] else light
                    out[k*4:k*4+3] = bytes(min(255,int(ch*factor)) for ch in tex[idx:idx+3])
    # 같은 배율의 직립 인체 눈금
    baseline = round(oy+scale*max(ys))
    for x,y,w,h,c in [(1,0,4,4,89),(0.5,4,5,6,62),(1,10,1.8,6,83),(3.2,10,1.8,6,83)]:
        row = bytes((c,c,c+8,255))*round(w*scale)
        for j in range(round((y-16)*scale),round((y+h-16)*scale)):
            i = ((baseline+j)*size+round((x+2)*scale))*4
            out[i:i+len(row)] = row
    return out


def sheet(name,rows,size):
    result = bytearray()
    for views in rows:
        tiles = [render(i,textures[i],az,el,size,angles(i,mode)) for i,az,el,mode in views]
        for y in range(size):
            for tile in tiles:
                result.extend(tile[y*size*4:(y+1)*size*4])
    png(MOD.parent/'design/models/ender_dragon/preview'/f'{name}.png',
        size*len(rows[0]),size*len(rows),result)


if __name__=='__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--preview',action='store_true')
    args = parser.parse_args()
    textures = [texture(i) for i in range(2)]
    java()
    if args.preview:
        sheet('phases',[[(i,a,e,'rest') for a,e in [(0,6),(34,13),(90,4),(142,24),(180,60)]]
                        for i in range(2)],480)
        sheet('poses',[[(0,180,90,'open'),(0,36,29,'open'),(0,8,6,'open'),(0,72,10,'strike')],
                       [(1,38,8,'roar'),(0,70,12,'down'),(1,10,-8,'rest'),(1,180,83,'rest')]],500)
