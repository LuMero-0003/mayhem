"""공성 거인 생성기. --preview로 자세와 단계별 시트를 함께 그린다."""
import argparse
import math
import random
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


hips = part('hips', None, (0, -8, 0))
box(hips, 'jointHip', -11, -11, -7, 22, 9, 14)
box(hips, 'belt', -9, -10, -10, 18, 6, 11)
t = part('torso', hips, (0, -13, 0), (5, 0, 0))
box(t, 'back', -16, -55, -2, 32, 32, 15)
box(t, 'waist', -14, -25, 0, 28, 14, 11)
box(t, 'jointChest', -12, -43, -12, 24, 33, 14)
for s in (-1, 1):
    box(t, 'collar'+str(s), s*12-7, -54 if s==1 else -57, -13, 14, 22, 18)
    box(t, 'rib', s*14-2, -34, -12.5, 4, 20, 10)
    box(t, 'lip', s*5-2, -45, -15, 4, 5, 5)
box(t, 'sill', -11, -14, -14, 22, 4, 5)
h = part('head', t, (0, -43, -10), (-5, 0, 0))
box(h, 'face', -4, -51, -14.5, 8, 9, 10)
box(h, 'brow', -4.5, -53, -16, 9, 4, 11)
arch = part('arch', t, (0, -40, -14), mask=3)
box(arch, 'arch', -13, -42, -16, 26, 4, 6)
for x in (-13, -5, 3, 11):
    box(arch, 'tooth', x-.5, -39, -16.2, 3, 3, 4)

# 문짝의 기준점은 왼쪽 위 경첩이다.
g = part('gate', t, (11, -34, -16))
for name, mask, rot in [('straight', 1, (0,0,0)), ('bent', 2, (0,0,0)),
                        ('torn', 4, (-6,-120,11))]:
    p = part(name, g, (11,-34,-16), rot, mask)
    if mask != 4:
        box(p, 'light', -10,-35,-14.45,20,21,3)
    for y in (-36,-17):
        box(p,'ironRail',-12,y,-17,24,3,3)
    for x in (-11,9):
        box(p,'ironPost',x,-34,-16.6,2,18,2)
    for i in range(4):
        x = -7+4*i
        if mask == 2:
            for j in range(2):
                q = part(f'bar_{i}_{j}', p, (x+1,-25,-16), (0,0,(11-i*2)*(1-2*j)),2)
                box(q,'ironBarHalf',x-1,-35+j*9,-16.4,2,10,2)
        else:
            box(p,'ironBar',x,-34,-16.4,2,18,2)
c = part('core', t, (0,-25,-14),mask=4)
box(c,'jade',-7,-32,-19,14,14,11)
box(c,'jadeCap',-5,-34,-17,10,18,8)
box(c,'jadeSide',-9,-30,-17.5,18,10,8)

a = part('left_arm', t, (20,-43,0), (-9,0,-12))
box(a,'jointArm',15,-46,-6,15,24,12)
box(a,'towerBase',18,-48,-10,17,18,20)
# 탑 바닥은 수평에 가깝게 보정한다.
for name,mask in [('tower_top',1),('tower_stump',6)]:
    p = part(name,a,(26,-47,0),(4,0,12),mask)
    if mask==1:
        box(p,'tower',18,-61,-7,15,16,14)
        box(p,'parapet',17.5,-64,-7.5,16,4,15)
        box(p,'jointHole',19,-64.2,-6,13,1,12)
        for x,z,y in [(17,-8,-66),(29,-8,-67),(17,4,-68),(29,4,-66),(17,-2,-68)]:
            box(p,'turret'+str(y),x,y,z,4,-62-y,4)
    else:
        box(p,'ruin',18,-53,-6,15,8,12)
        box(p,'pool',19,-53.8,-5,13,1,10)
        for x,z in [(18,-8),(30,-8),(18,5),(30,5),(24,5),(30,-2),(18,-2)]:
            box(p,'shard',x,-56-(x+z)%3,z,3,6,3)
f = part('left_forearm',a,(25,-24,0),(-8,0,2))
box(f,'jointElbow',19,-27,-6,12,7,12)
box(f,'fist',18,-22,-9,15,22,18)

r = part('right_arm',t,(-20,-45,0),(-22,0,14))
box(r,'jointSocket',-26,-49,-5,13,11,10)
box(r,'mantle',-39,-63,-12,23,16,24)
box(r,'ridge',-39.3,-64,-12.2,10,18,25)
box(r,'oak',-35.5,-55.9,-8,17,34,16)
box(r,'ironBand',-37,-35,-10,20,7,20)
b = part('right_forearm',r,(-27,-22,0))
box(b,'oak',-35.5,-21.95,-8,17,34,16)
p = part('whole_band',b,(-27,-10,0),mask=1)
box(p,'ironBand',-37,-14,-10,20,7,20)
p = part('split_band',b,(-27,-10,0),mask=6)
box(p,'ironHook',-37,-14,-10,4,7,20)
box(p,'ironBreak',-36,-14,8,18,7,3)
q = part('flap',p,(-18,-10,-9),(0,0,20),6)
box(q,'ironBreak',-33,-13,-11,18,7,3)
box(p,'ironHook',-20,-14,-9,4,7,20)
m = part('ram_head',b,(-27,10,0),(7,0,-10))
box(m,'ironHead',-38,10,-11,22,15,22)
for x in (-35,-22):
    for y in (13,20):
        box(m,'ironBolt',x,y,-12,3,3,2)

for side,s in [('left',1),('right',-1)]:
    x = 12*s
    l = part(side+'_leg',None,(x,-6,0),(0,0,-s*10))
    box(l,'thigh',x-8,-9,-10,16,14,20)
    box(l,'jointKnee',x-6,3,-7,12,6,14)
    k = part(side+'_shin',l,(x,6,0),(0,0,s*10))
    box(k,'shin',x-7,7,-9,14,13,18)
    box(k,'ironFoot',x-8,18.18,-12,16,6,22)

# 돌출된 외피 잔편
for parent,origin,points in [
    (r,(-27,-52,0),[(-36,-63,-13),(-26,-56,-13)]),
    (t,(0,-35,0),[(8,-54,-14),(-14,-42,-15),(-12,-17,-14),(4,-30,11)]),
    (a,(25,-42,0),[(27,-47,-11)])]:
    p = part(parent+'_shell',parent,origin,mask=6)
    for point in points:
        box(p,'plate',*point,6,4,3)

for i,(x,y,z,n) in enumerate([(-9,-70,4,6),(5,-65,-6,4),(34,-65,6,7),(43,-54,-5,3)],1):
    p = part('debris_'+str(i),None,(x,y,z), (0,i*13,0),4)
    box(p,'chip'+str(i),x-n/2,y-n/2,z-n/2,n,n,n)


# 맞닿는 면에만 미세 간격을 둔다.
def separate():
    used = [set() for _ in range(3)]
    for i,(p,key,pos) in enumerate(BOXES):
        coords = []
        for u,n,planes in zip(pos,SIZES[key],used):
            while round(u,4) in planes or round(u+n,4) in planes:
                u += .002
            planes.update((round(u,4),round(u+n,4)))
            coords.append(round(u,4))
        # 핵은 경계에 정확히 맞춘다. 기존 부품의 미세 간격 계산 순서는 유지한다.
        if p != 'core':
            BOXES[i] = p,key,tuple(coords)


# 전개도의 빈 모서리에도 작은 부품을 넣는다.
def pack(order):
    rows = [0]*256
    uv = {}
    for key,(w,h,d) in order:
        width = 2*(w+d)
        for y in range(257-d-h):
            above = below = 0
            for row in rows[y:y+d]:
                above |= row
            for row in rows[y+d:y+d+h]:
                below |= row
            x = 0
            while x+width <= 256:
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
    lines = ['// gen_siege_giant.py 자동 생성', 'package com.mayhem.client.raid;', '']
    for cls in ['PartPose','builders.CubeListBuilder','builders.LayerDefinition',
                'builders.MeshDefinition','builders.PartDefinition']:
        lines.append('import net.minecraft.client.model.geom.'+cls+';')
    lines += ['', 'final class SiegeGiantGeometry {',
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
    lines += [',\n'.join(entries)+');','']+body+['        return LayerDefinition.create(mesh, 256, 256);','    }','}']
    code = '\n'.join(lines)+'\n'
    assert code.count('(')==code.count(')') and code.count('{')==code.count('}')
    path = MOD/'src/client/java/com/mayhem/client/raid/SiegeGiantGeometry.java'
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_bytes(code.encode())


separate()
# 부서진 문틀 안쪽의 쇠 고정쇠와 석재 쐐기
for side in (-1,1):
    box(c,'ironGrip',side*10-1.5,-30,-16.8,3,11,5)
    for y in (-33,-20):
        box(c,'socket',side*8-3,y,-16.9,6,4,6)
box(c,'ironSeat',-6,-17,-15.6,12,3,5)
box(c,'socket',-4,-36,-16.1,6,4,6)
# 등판에서 떨어져 들린 줄눈. 뒤에서 보면 +X가 왼쪽이다.
box(t,'fractureL',4.9,-42,12.6,3,5,2)
box(t,'fractureR',-8.2,-37,12.3,3,5,3)
box(t,'fractureL',4.2,-25,10.4,3,5,2)
rng = random.Random(42)
for attempt in range(500):
    def score(item):
        w,h,d = item[1]
        return -(w+d+(h+d)*(attempt%5)*.22)*rng.uniform(.8,1.2)
    UV = pack(sorted(SIZES.items(),key=score))
    if UV:
        print('layout',attempt)
        break
assert UV
print(len(BOXES), 'boxes', len(PARTS), 'parts')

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


lime = palette('897361 a38c78 b89f88 c6af98 d2bca6 e5d1bb')
rock = palette('29252a 352f34 423b40 51484a 5e5353 706363')
iron = palette('27232a 342f35 443d43 50484e 6c6165 97898a')
wood = palette('573820 704828 895731 a56c3d b77f4c cb9356')
moss = palette('44431d 565622 696925 7b7b2a 939637 a4a442')
green = palette('058536 04bb51 13df69 30f682 69ffa7 adffd0')


# 0~3은 빛을 받는 옥의 단면, 4부터 자체 발광.
ore = palette('071b1b 09352c 086042 079352 0ac566 21e97c 52ffa1 91ffc2 e1ffdc')
emissive = set(green + ore[4:])
# 14픽셀 정면. 좌상단 반사광과 안쪽 심을 분리한다.
heart = (
    '11122366543211',
    '12457855333221',
    '14665425332251',
    '16542225622541',
    '15422257665231',
    '14323578654331',
    '13345788754421',
    '12555688763342',
    '15233578642351',
    '14223467522241',
    '13224256432341',
    '12242245344521',
    '11233345453211',
    '01112234221110',
)


def gem(key,face,x,y,w,h,stage):
    if key=='light':
        if face!='F':
            return 0
        i,j = x-3,y-3
        if 0<=i<14 and 0<=j<14:
            return max(3,int(heart[j][i])-(stage==0 and abs(i-6.5)<3))
        distance = abs(x-9.5)+abs(y-9.5)
        return 4 if distance<11 else 2 if distance<14 else 0
    if face=='F':
        if key=='jade':
            return int(heart[y][x])
        i,j = (x,y) if key=='jadeCap' else (y,x)
        if j in (0,17):
            return 2 if 3<=i<7 else 1
        return int(('1344553321' if j==1 else '1122334431')[i])
    # 측면의 절리와 돌 속으로 잠기는 뿌리
    i,d = (x,h-1-y) if face in 'TD' else (y,x if face=='R' else w-1-x)
    if face=='B' or d>=6:
        return 0
    if d==0:
        return 4 if 3<=i<=7 else 2
    return max(0,(4 if i+d<8 else 3)-d//2-(face in 'DR'))


# 비스듬히 겹친 광맥. 가장 굵은 마디의 11×18 원화
vein = (
    '01123543210',
    '01235443210',
    '01365432321',
    '02454323531',
    '02543245641',
    '12432467531',
    '12324587521',
    '12246886421',
    '13457864321',
    '14567643531',
    '13556435431',
    '12465345421',
    '01254456321',
    '01134564221',
    '01245653231',
    '01235542421',
    '01124435321',
    '00123454210',
)


def fissure(key,stage):
    # 가로 좌표는 뒷면 중심 기준. 허리 위 두 줄은 등판에 가려진다.
    courses = {
        'back': [(5,8,1,2),(8,12,-1,2),(12,16,-3,2),(16,18,-3,4),
                 (18,24,-5,4),(24,27,-4,5),(27,30,-2,5),(30,32,-2,3)],
        'waist': [(0,6,-2,3),(6,10,-3,1),(10,14,-2,1)],
        'jointHip': [(0,3,-2,1),(3,6,-1,0)]
    }
    result = {}
    cracks = {}
    if key=='back':
        def crack(*points):
            for (x,y),(a,b) in zip(points,points[1:]):
                for j in range(min(y,b),max(y,b)+1):
                    for i in range(min(x,a),max(x,a)+1):
                        cracks[i,j] = ore[4 if stage==0 else 5]
        crack((19,0),(19,5),(17,5))
        crack((19,23),(24,23),(24,17),(28,17))
        if stage:
            crack((6,0),(6,8),(10,8),(10,13),(13,13))
    for start,end,left,right in courses.get(key,()):
        lo = left - (stage>=1 and right-left>=3)
        hi = right + (stage==2 and right-left>=3)
        for y in range(start,end):
            mid = (left+right)//2
            for i in range(lo-2,hi+2):
                gap = min(i-lo,hi-1-i)
                if gap<0:
                    if gap==-1:
                        rgb = (24,23,29)
                    elif y==start or y%6==0:
                        rgb = lime[3] if stage==0 else rock[5]
                    else:
                        rgb = rock[3 if i<lo else 2]
                else:
                    if key=='back' and y>=14:
                        value = int(vein[y-14][i+6]) if i<5 else 1
                    else:
                        ridge = mid + (y%6>=4 and right-left>=3)
                        value = 5-2*abs(i-ridge)+(y%6==3)+(key=='waist' and y<6)
                    if gap==0 and hi-lo>3:
                        value = min(value,3)
                    rgb = ore[max(1,min(8,value+stage-1))]
                result[i+SIZES[key][0]//2,y] = rgb
    result.update(cracks)
    return result


def texture(stage):
    base = bytearray(256*256*4)
    glow = bytearray(len(base))
    core = bytearray(len(base))
    rand = random.Random(563)
    noise = [rand.randrange(256) for _ in range(8192)]

    def n(x,y,s=0):
        return noise[(x*239+y*101+s*929+seed)%8192]

    for seed,key in enumerate(SIZES):
        for face,u,v,w,h,*_ in faces(key):
            top = face in 'TD'
            # 꺾인 선을 따라 균열을 잇는다.
            lines = set()

            def line(*points):
                for (x,y),(a,b) in zip(points,points[1:]):
                    length = max(abs(a-x),abs(b-y),1)
                    for j in range(length+1):
                        i = round(x+(a-x)*j/length)
                        k = round(y+(b-y)*j/length)
                        lines.update(((i,k),(i+1,k),(i,k+1)))
            if key in ('ridge','mantle') and face=='T':
                line((0,9),(10,9),(10,12),(23,12))
            if key=='ridge' and face=='F':
                line((0,5),(9,5))
            if key=='mantle' and face=='F':
                line((0,4),(12,4),(12,7),(22,7))
            if key=='mantle' and face=='R':
                line((0,7),(11,7))
            if key=='ridge' and face=='L':
                line((9,0),(9,5),(24,5))
            if key=='mantle' and face=='R':
                line((11,0),(11,13))
            if key=='collar-1':
                if face=='T':
                    line((0,6),(5,6),(5,10),(10,10),(10,18))
                    line((10,10),(10,3),(13,3))
                if face=='R':
                    line((14,0),(14,3))
                if face=='F':
                    line((10,0),(10,7),(12,7),(12,13 if stage else 9))
            if key=='back':
                if face=='T':
                    line((0,11),(7,11),(7,8),(11,8),(11,0))
                    if stage:
                        line((11,8),(18,8),(18,5),(24,5),(24,0))
            if key=='collar1':
                if face=='T':
                    line((4,0),(4,7),(8,7),(8,10),(14,10))
                if stage and face=='F':
                    line((13,11),(10,11),(10,15),(7,15),(7,20))
            if key=='towerBase':
                if face=='T':
                    line((0,16),(14,16),(14,3),(0,3))
                if face=='F' and stage==0:
                    line((0,1),(14,1),(14,0))
                if stage and face in 'FB':
                    line((0,10),(4,10),(4,6),(9,6),(9,2))
            if stage==2 and face in 'FB':
                if key=='thigh':
                    line((10,1),(10,6),(7,6),(7,14))
                if key=='jointKnee':
                    line((5,0),(5,6))
                if key=='shin':
                    line((6,0),(6,4),(4,4),(4,10),(3,10),(3,12))
                if key=='ironHead':
                    line((11,0),(11,3),(8,3),(8,7),(11,7),(11,11),(9,11),(9,15))
            if stage==2 and key=='ironHead' and top:
                line((11,h),(11,0))

            wound = fissure(key,stage) if face=='B' else {}

            for y in range(h):
                for x in range(w):
                    row = y//6
                    col = (x+row%2*5)//10
                    edge = (x+row%2*5)%10
                    grain = n(x//2,y//2)%5
                    fleck = (grain==0)-(grain==4)
                    patch = n(x//4,y//4,1)%7
                    dark = (key.startswith('joint') or key in ('face','ruin','shard'))
                    if stage and key in ('back','waist','collar1','collar-1','towerBase',
                                         'mantle','ridge','rib','thigh','shin','sill','belt','lip'):
                        wear = patch + n(x//8,y//8,2)%6
                        if key in ('shin','belt') and stage==1:
                            wear = 20
                        if key in ('ridge','thigh','mantle') and stage==1:
                            wear += 3
                        dark = wear < (7 if stage==1 else 10) or (x,y) in lines
                    if key=='fist' and stage==2 and y<5 and patch<5:
                        dark = True
                    pal = rock if dark else lime
                    val = 3+n(col,row,3)%2 + fleck*(grain==0 or patch<3)
                    if y%6==5 or edge==9:
                        val -= 1
                    if y%6==0 or y==0:
                        val += 1
                    if dark:
                        val -= 2
                    elif patch<2 and n(x//6,y//6,4)%3==0 and key not in ('brow','arch','tooth','lip'):
                        pal = moss
                    if stage==2 and key in ('thigh','shin') and x>=w-4 and y<6:
                        pal,val = lime,3+fleck
                    if key=='shin' and y<3+n(x//3,0)%3 and x<8 and not dark:
                        pal = moss
                    if key=='arch' and y==h-1:
                        val = 1
                    if key.startswith('oak'):
                        pal = wood
                        val = 2+n(x//4,1)%3 + n(x//2,y//6,2)%3-1
                        if x%4==0:
                            val -= 2
                        if (patch==0 or (y>22 and x<4 and grain<3)) and y>15 and x<8:
                            pal = moss
                    if key.startswith('iron'):
                        pal = iron
                        val = 2+(n(x//3,y//3)%4==0)
                        if y==0 or key=='ironBolt':
                            val = 5 if y==0 else 4
                        if y==h-1 or x==w-1:
                            val -= 1
                        if key in ('ironRail','ironPost','ironBand','ironBreak','ironHook') and not top:
                            i,j = (y,x) if key=='ironPost' else (x,y)
                            if h==7:
                                if i%10 in (3,4,5) and 2<=j<=4:
                                    val = 5 if j==2 else 4
                            elif i%4 in (1,2) and j==1:
                                val = 4
                    if key=='ruin' and y<2 and not top:
                        pal,val = green,1-y
                    if key=='tower' and face in 'FRB' and 8<=x<=9 and 2<=y<=8:
                        pal,val = rock,0
                    if key=='face':
                        val = 1+(grain==0)
                        if face=='F' and x in (1,2,5,6) and y in (3,4):
                            pal,val = green,3+(x+y)%2
                    if key=='pool':
                        pal = green
                        val = 4-min(3,int(5*max(abs((x+.5)/w-.5),abs((y+.5)/h-.5))))+(grain==1)
                    if key.startswith('chip') and (face=='D' or not top and y>=h-2):
                        pal,val = green,3
                    if (x,y) in lines:
                        pal,val = green,2+(n(x//3,y//3)%3)
                    if pal is not green and face=='D':
                        val -= 2
                    rgb = pal[min(5,max(0,val))]
                    if key.startswith('fracture'):
                        i = x if key=='fractureR' else w-1-x
                        if face=='B':
                            level = (1,3,2)[i]
                            if y==0 or (i==1 and y<3):
                                level += 2
                            if y==h-1 or (i==0 and y>=3):
                                level = 0
                        else:
                            level = 4 if face=='T' else 1
                        rgb = (rock if stage else lime)[level]
                    if key=='socket':
                        rgb = lime[4 if y==0 else 2 if y<h-1 else 0]
                        if face=='F' and (x==w-1 or (x,y) in ((2,0),(2,1),(3,1),(3,2))):
                            rgb = rock[2]
                    if key=='ironGrip' and face=='F' and x==1 and y in (2,8):
                        rgb = iron[5]
                    if key.startswith('jade') or key=='light':
                        rgb = ore[gem(key,face,x,y,w,h,stage)]
                    color = bytes((*wound.get((x,y),rgb),255))
                    i = ((v+y)*256+u+x)*4
                    assert 0<=u+x<256 and 0<=v+y<256 and not base[i+3]
                    base[i:i+4] = color
                    if tuple(color[:3]) in emissive:
                        glow[i:i+4] = color
                        if key.startswith('jade') or key=='light':
                            core[i:i+4] = color
    for i in range(0,len(base),4):
        assert bool(glow[i+3]) == (tuple(base[i:i+3]) in emissive)
    folder = MOD/'src/main/resources/assets/mayhem/textures/entity/boss'
    for label,data in [('',base),('glow_',glow),('core_',core)]:
        png(folder/f'siege_giant_{label}{stage}.png',256,256,data)
    return base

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


def world(pt,p,pose):
    while p:
        parent,pivot,rot,_ = PARTS[p]
        if pose:
            angle = {'right_arm':-100,'torso':15,'left_leg':15,'right_leg':-15}.get(p)
            if angle is not None:
                rot = math.radians(angle),rot[1],rot[2]
        pt = tuple(a+b for a,b in zip(pivot,rotate(sub(pt,pivot),rot)))
        p = parent
    return pt


def render(stage,tex,az,el,size,pose,focus=False):
    # 직교 투영 후 각 면의 역행렬로 가장 가까운 픽셀을 읽는다.
    yaw = math.radians(az)
    pitch = math.radians(el)
    polys = []
    corners = []
    for p,key,pos in BOXES:
        if not PARTS[p][3] & (1<<stage):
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
    scale = size/max(110,max(xs)-min(xs)+10,max(ys)-min(ys)+10)
    ox = (size-scale*(min(xs)+max(xs)))/2
    oy = (size-scale*(min(ys)+max(ys)))/2
    if focus:
        scale = size // 52
        center = world((0,-25,-16) if az==0 else (0,-28,13),'torso',False)
        ox = size/2
        oy = size/2-scale*rotate(rotate(center,(0,yaw,0)),(pitch,0,0))[1]
    out = bytearray(bytes((111,108,107,255))*size*size)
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
                    depth[k] = z
                    idx = ((v+int(t*h))*256+u+int(s*w))*4
                    r,g,b = tex[idx:idx+3]
                    factor = 1 if (r,g,b) in emissive else light
                    out[k*4:k*4+3] = bytes(min(255,int(ch*factor)) for ch in (r,g,b))
    return out


def sheet(name,views,stages,size):
    width = size*len(stages)
    result = bytearray()
    for az,el in views:
        tiles = [render(i,textures[i],az,el,size,name=='pose',name=='weakpoints') for i in stages]
        for y in range(size):
            for tile in tiles:
                result.extend(tile[y*size*4:(y+1)*size*4])
    png(MOD.parent/'design/models/siege_giant/preview'/f'{name}.png',width,size*len(views),result)


if __name__=='__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--preview',action='store_true')
    args = parser.parse_args()
    textures = [texture(i) for i in range(3)]
    java()
    if args.preview:
        sheet('phases',[(0,7),(32,18),(145,32),(-20,60)],range(3),512)
        sheet('pose',[(48,13)], [1],720)
        sheet('weakpoints',[(0,-5),(180,5)],range(3),520)
