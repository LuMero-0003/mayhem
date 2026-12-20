"""Keraunos | Run blender -b -P build_keraunos.py"""
from pathlib import Path
from collections import defaultdict
import struct
import zlib
import math
import bpy
import numpy as np
from mathutils import Vector

ROOT = Path(__file__).resolve().parent
SIZE = 256
# All layout coordinates below are in texels, measured from the bottom left.
# Lightning and wrap paintings sit beside a bank of
# 16 padded gradient strips, like a traditional game-art trim sheet.
SUN, GOLD, HONEY, AMBER, BRONZE, UMBER, INK, BLUE, AZURE, ICE, SKY, SEA, LAPIS, NIGHT, FLASH, PEARL = range(16)
ramps = [
    ('ffe190','fff2bc'), ('f4b644','ffda7a'), ('de962c','f5bc4a'),
    ('bc7320','df982d'), ('a35a19','c47c24'), ('884418','ad601b'),
    ('193457','193457'), ('193457','193457'), ('193457','193457'),
    ('169aff','169aff'), ('169aff','169aff'), ('169aff','169aff'),
    ('169aff','169aff'), ('193457','193457'), ('169aff','169aff'),
    ('fff2bc','fff2bc'),
]

def rgb(s):
    return np.array(list(bytes.fromhex(s)), dtype=float)

def mix(a,b,k):
    return a+(b-a)*np.clip(k,0.,1.)[...,None]

def gradient(x, stops):
    keys, colors = zip(*stops)
    colors = np.array([rgb(c) for c in colors])
    return np.stack([np.interp(x,keys,v) for v in colors.T],axis=-1)

def smooth(t):
    t=np.clip(t,0,1)
    return t*t*(3-2*t)

def paint_arc(x,y):
    # Follow the existing tapered UVs. Extend the edge colour into the gutter.
    width=54*np.clip((251-y)/79,.01,1)
    t=abs(x-60)/width
    col=mix(rgb('ffffff'),rgb('59b8ff'),smooth((t-.17)/.66))
    col=mix(col,rgb('2379eb'),smooth((t-.84)/.16))
    return mix(col,rgb('ffffff'),smooth((y-247)/4))

def paint_wrap(x,y):
    # One broad reflection and four bands aligned to alternate mesh grooves.
    u=(x-144)/19
    col=gradient(u,[(-1,'ce8225'),(-.3,'fff0a2'),(.54,'ecaa32'),(1,'c67a20')])
    band=abs((y-8)%60-30)
    return mix(col,col*[.64,.51,.38],(band<3.5).astype(float))

def paint_trim(i,x,y):
    # swatch() maps each face to x=183.12..239.36 and local y=4.4..11.6.
    u=(x-183.12)/56.24
    v=(y%16-4.4)/7.2
    col=mix(*map(rgb,ramps[i]),smooth(u))
    if i==SUN:
        col=mix(col,rgb('fff9d7'),smooth((abs(v-.5)-.30)/.16))
    if i==LAPIS:
        # Use the narrow part of the shared swatch sampled by a single facet.
        col=mix(col,rgb('ffffff'),(np.hypot((u-.46)/.22,np.maximum(v,0)/.19)<1).astype(float))
    return col

def write_texture(path):
    # Supersample the inlays and bleed the paintings several pixels past every cut.
    atlas=np.zeros((SIZE,SIZE,3),dtype=float)
    yy,xx=np.mgrid[0:256,0:256]
    for dx in (.125,.375,.625,.875):
        for dy in (.125,.375,.625,.875):
            x,y=xx+dx,yy+dy
            atlas[:,:120]+=paint_arc(x[:,:120],y[:,:120])/16
            atlas[:,120:168]+=paint_wrap(x[:,120:168],y[:,120:168])/16
            for i in range(len(ramps)):
                b=np.s_[i*16:i*16+16,168:]
                atlas[b]+=paint_trim(i,x[b],y[b])/16
    rgba=np.full((256,256,4),255,dtype=np.uint8)
    rgba[:,:,:3]=np.uint8(np.rint(np.clip(atlas,0,255)))
    # Write straight RGBA bytes, regardless of Blender's display transform.
    def chunk(typ,body):
        return struct.pack('>I',len(body))+typ+body+struct.pack('>I',zlib.crc32(typ+body))
    raw=b''.join(b'\0'+row.tobytes() for row in rgba[::-1])
    with path.open('wb') as f:
        f.write(b'\x89PNG\r\n\x1a\n')
        f.write(chunk(b'IHDR',struct.pack('>2I5B',256,256,8,6,0,0,0)))
        f.write(chunk(b'sRGB',b'\0'))
        f.write(chunk(b'IDAT',zlib.compress(raw,9)))
        f.write(chunk(b'IEND',b''))


# Geometry is laid out in thousandths of a block. Construct one welded skin,
# with the same right-handed frame in the file and in the modeling scene.
verts, faces, coords = [], [], {}
def vertex(pt):
    k=tuple(round(float(n)/1000,8) for n in pt)
    if k not in coords:
        coords[k]=len(verts)
        verts.append(k)
    return coords[k]

def swatch(pts,style):
    # Project along the dominant plane. Keep triangles from the same panel
    # together in the atlas and maintain a four-pixel gutter on each side.
    if isinstance(style,tuple):
        style,lo,hi=style
    else:
        lo,hi=.12,.86
    arr=np.asarray(pts,dtype=float)
    n=np.abs(np.cross(arr[1]-arr[0],arr[-1]-arr[0]))
    ij=((1,2),(0,2),(0,1))[np.argmax(n)]
    p,q=arr[:,ij].T
    if np.ptp(q)>np.ptp(p)*1.1:
        p,q=q,p
    def norm(v):
        return (v-v.min())/max(.00001,np.ptp(v))
    u=174+76*(lo+(hi-lo)*norm(p))
    v=16*style+4.4+7.2*norm(q)
    return list(zip(u,v))

def panel(pts,style=GOLD,uv=None):
    if uv is None and len(pts)>3:
        for i in range(1,len(pts)-1):
            panel([pts[0],pts[i],pts[i+1]],style)
        return
    if uv is None:
        uv=swatch(pts,style)
    ids=[vertex(p) for p in pts]
    assert len(pts)==len(uv) and len(set(ids))==len(ids)
    for i in range(1,len(pts)-1):
        tri=(0,i,i+1)
        faces.append(([ids[j] for j in tri],[uv[j] for j in tri]))

def bridge(a,b,colors,uv=None):
    for i in range(len(a)-1):
        ps=[a[i],a[i+1],b[i+1],b[i]]
        panel(ps,colors[i] if isinstance(colors,list) else colors, uv=uv(i,ps) if uv else None)


def handle():
    for s in (-1,1):
        for d in (-1,1):
            def ring(y,r,k=.707107,depth=None,lift=0):
                z=depth or r
                return [(0,y,d*z),(s*r*k,y+k*lift,d*z*k),(s*r,y+lift,0)]
            last=ring(-110,25)
            v=8
            for i in range(8):
                for t,r in ((.12,27.5),(.78,27.5),(1.,25)):
                    f=(i+t)/8
                    row=ring(-110+220*f,r,lift=11*math.sin(math.pi*f)*s)
                    h=8+240*f
                    def wrap(j,ps):
                        return [(144+s*9.5*(j+(k in (1,2))),h if k>1 else v) for k in range(4)]
                    bridge(last,row,None,wrap)
                    last,v=row,h
            for end in (-1,1):
                last=ring(end*110,25)
                for y,r,k,z,c in [
                    (113,32,.74,29,SUN),(119,32,.74,29,GOLD),
                    (121,29,.74,26,AMBER),(124,29,.74,26,UMBER),
                    (127,35,.85,29,SUN),(132,35,1,26,GOLD)]:
                    row=ring(end*y,r,k,z)
                    bridge(last,row,[c,HONEY if c==GOLD else c])
                    last=row
                crown(s,d,end)

def crown(s,d,end):
    # Stepped palmette, recessed blue channel and a high-set cut crystal.
    layers=[
      [(0,268,12),(38,219,20),(60,209,18),(113,248,7),(96,182,15),(69,155,19),(35,132,26),(0,132,26)],
      [(0,253,23),(35,211,29),(61,201,26),(104,234,15),(90,186,23),(65,161,28),(33,138,31),(0,138,31)],
      [(0,232,21),(30,201,26),(63,191,22),(90,212,18),(80,188,21),(60,170,26),(29,147,28),(0,147,28)],
      [(0,226,29),(28,198,32),(62,188,29),(82,202,26),(75,188,27),(55,173,31),(26,151,34),(0,151,34)],
      [(0,221,36),(25,196,38),(45,187,34),(65,188,31),(60,182,32),(40,178,35),(23,155,38),(0,155,38)],
      [(0,216,37),(17,198,39),(26,189,39),(32,184,38),(26,179,39),(17,171,39),(10,164,38),(0,159,38)],
      [(0,212,33),(14,196,34),(22,188,34),(26,184,34),(22,180,34),(14,173,34),(8,167,34),(0,163,33)],
      [(0,203,44),(9,193,44),(13,187,44),(16,184,44),(13,181,44),(9,176,44),(5,172,44),(0,169,44)]]
    rows=[[(s*x,end*y,d*z) for x,y,z in row] for row in layers]
    if d>0:
        for j,(a,b) in enumerate(zip(rows[0][:6],rows[0][1:])):
            rev=lambda p:(p[0],p[1],-p[2])
            if j==5:
                m=(*b[:2],0)
                panel([a,b,m],AMBER)
                panel([a,m,rev(a)],HONEY)
                panel([rev(a),m,rev(b)],AMBER)
            else:
                panel([a,b,rev(b),rev(a)],[GOLD,HONEY,GOLD,HONEY,AMBER][j])
    for i,colors in enumerate([
        [SUN,GOLD,SUN,GOLD,HONEY,GOLD,SUN],
        [AMBER,BRONZE,AMBER,SUN,HONEY,BRONZE,BRONZE],
        [BLUE,INK,BLUE,AZURE,BLUE,INK,BLUE],
        [SUN,GOLD,SUN,HONEY,AMBER,HONEY,GOLD],
        [GOLD,HONEY,AMBER,GOLD,SUN,GOLD,SUN],
        [BRONZE,UMBER,INK,INK,BRONZE,AMBER,HONEY],
        [ICE,FLASH,SKY,SEA,LAPIS,SEA,SKY] if s*d*end<0 else
        [SEA,LAPIS,SEA,SKY,FLASH,ICE,SKY]]):
        bridge(rows[i],rows[i+1],colors)
    for i,(a,b) in enumerate(zip(rows[-1],rows[-1][1:])):
        panel([a,b,(0,end*185,d*47)],[ICE,SKY,FLASH,ICE,SKY,SEA,FLASH][i])


def discharge(end,side=0):
    # Mitered cross sections through the sawtooth. Each pair goes from
    # one cutting edge to the other. Forks terminate inside the gold sockets.
    if side:
        cuts=[(55,181,84,181,9,6),(134,308,189,353,10,94),
              (107,297,160,338,8,172)]
        tip=(190,516)
    else:
        cuts=[(-48,184,48,184,14,6),(-119,480,-1,377,15,59),
              (-9,430,94,326,15,82),(-95,711,11,607,13,148),
              (22,650,118,559,11,172)]
        tip=(0,920)
    def place(x,y,z):
        if end<0:
            if side:
                y=181+(y-181)*.66
            else:
                y=185+(y-185)*395/735
        return (end*(side or 1)*x,end*y,z)
    # Double bevel with a narrow luminous spine.
    stops=[(0,1),(.29,.94),(.57,.78),(.78,.52),(.94,.19),(1,0)]
    for s in (-1,1):
        for d in (-1,1):
            rows=[]
            for x,y,X,Y,z,v in cuts:
                row=[]
                for t,h in stops:
                    f=.5+.5*s*t
                    row.append(place(x+(X-x)*f,y+(Y-y)*f,d*z*h))
                rows.append(row)
            for j,(a,b) in enumerate(zip(rows,rows[1:])):
                def arc(i,ps):
                    return [(60+54*s*stops[i+(k in (1,2))][0],cuts[j+(k>1)][-1])
                            for k in range(4)]
                bridge(a,b,None,arc)
            for i,(a,b) in enumerate(zip(rows[-1],rows[-1][1:])):
                panel([a,b,place(*tip,0)],uv=[(60+s*54*stops[i][0],172),
                      (60+s*54*stops[i+1][0],172),(60,251)])
            for a,b in zip(rows[0],rows[0][1:]):
                panel([a,b,place((cuts[0][0]+cuts[0][2])/2,cuts[0][1],0)],SEA)

def orient():
    # Propagate orientation over welded edges, then choose the positive volume.
    half=defaultdict(list)
    for i,(f,uv) in enumerate(faces):
        for a,b in zip(f,f[1:]+f[:1]):
            half[min(a,b),max(a,b)].append((i,a<b))
    links=defaultdict(list)
    for (a,b),neigh in half.items():
        assert len(neigh)==2, ('open/nonmanifold edge',verts[a],verts[b],neigh)
        (i,pa),(j,pb)=neigh
        links[i].append((j,pa==pb))
        links[j].append((i,pa==pb))
    unseen=set(range(len(faces)))
    while unseen:
        seed=min(unseen)
        flip={seed:False}
        todo=[seed]
        while todo:
            a=todo.pop()
            for b,delta in links[a]:
                reverse=flip[a]^delta
                if b not in flip:
                    flip[b]=reverse
                    todo.append(b)
                assert flip[b]==reverse
        unseen.difference_update(flip)
        vol=0
        for i in flip:
            f,uv=faces[i]
            if flip[i]:
                f.reverse()
                uv.reverse()
            a,b,c=[np.asarray(verts[j]) for j in f]
            vol+=np.dot(a,np.cross(b,c))
        if vol<0:
            for i in flip:
                f,uv=faces[i]
                f.reverse()
                uv.reverse()

def build(name,bolts):
    verts.clear()
    faces.clear()
    coords.clear()
    if bolts:
        for end in (-1,1):
            for side in (0,-1,1):
                discharge(end,side)
    else:
        handle()
    orient()
    mesh=bpy.data.meshes.new(name)
    mesh.from_pydata(verts,[],[f for f,uv in faces])
    mesh.update()
    assert not mesh.validate()
    mesh.shade_flat()
    uv_layer=mesh.uv_layers.new(name='Paint')
    for p,(_,uv) in zip(mesh.polygons,faces):
        for k,(u,v) in zip(p.loop_indices,uv):
            uv_layer.data[k].uv=(u/256,v/256)
    obj=bpy.data.objects.new(name,mesh)
    bpy.context.scene.collection.objects.link(obj)
    bpy.context.view_layer.objects.active=obj
    obj.select_set(True)
    return obj

def write_obj(path,name):
    # Explicit indices avoid coordinate conversion and MTL dependencies.
    tex={}
    polygons=[]
    normals=[]
    for indices,uv in faces:
        a,b,c=[np.asarray(verts[i]) for i in indices]
        n=np.cross(b-a,c-a)
        assert np.linalg.norm(n)>1e-12
        normals.append(n/np.linalg.norm(n))
        corners=[]
        for i,(u,v) in zip(indices,uv):
            t=(float(u)/SIZE,float(v)/SIZE)
            corners.append(f'{i+1}/{tex.setdefault(t,len(tex)+1)}/{len(normals)}')
        polygons.append('f '+' '.join(corners))
    with path.open('w',encoding='ascii',newline='\n') as f:
        f.write(f'# Keraunos | +Y toward long tip | 1 block per unit | keraunos.png\no {name}\n')
        for code,values in [('v',verts),('vt',tex),('vn',normals)]:
            for row in values:
                f.write(code+' '+' '.join('%.9f'%v for v in row)+'\n')
        f.write('s off\n'+'\n'.join(polygons)+'\n')


def verify_obj(path,bolts):
    """Read back the game file, independent of the authoring mesh."""
    from mathutils.bvhtree import BVHTree
    data={'v':[], 'vn':[], 'vt':[]}
    triangles=[]
    edges=set()
    for line in path.read_text(encoding='ascii').splitlines():
        tag,*args=line.split()
        if tag in data:
            data[tag].append(tuple(map(float,args)))
        elif tag=='f':
            assert len(args)==3
            corners=[tuple(int(i)-1 for i in a.split('/')) for a in args]
            for corner in corners:
                assert len(corner)==3
                assert all(0<=i<len(data[k]) for i,k in zip(corner,('v','vt','vn')))
            vi,ti,ni=zip(*corners)
            assert len(set(ni))==1
            n=np.array(data['vn'][ni[0]])
            a,b,c=[np.array(data['v'][j]) for j in vi]
            cross=np.cross(b-a,c-a)
            assert np.linalg.norm(cross)>1e-12
            assert np.linalg.norm(n-cross/np.linalg.norm(cross))<1e-7
            assert abs(np.linalg.det(np.diff([data['vt'][j] for j in ti],axis=0)))>1e-12
            for i,j in zip(vi,vi[1:]+vi[:1]):
                assert (i,j) not in edges
                edges.add((i,j))
            triangles.append(vi)
        else:
            assert tag in ('#','s','o')
    vs=data['v']
    assert 300<=len(triangles)<=1500
    assert all((b,a) in edges for a,b in edges)
    assert {a for a,b in edges}==set(range(len(vs)))
    assert len(set(vs))==len(vs)
    assert len(set(tuple(sorted(t)) for t in triangles))==len(triangles)
    assert set(vs)=={(x,y,-z) for x,y,z in vs}
    adjacent=defaultdict(set)
    for i,j in edges:
        adjacent[i].add(j)
    remaining=set(adjacent)
    volumes=[]
    while remaining:
        stack=[remaining.pop()]
        part=set(stack)
        while stack:
            for j in adjacent[stack.pop()]:
                if j in remaining:
                    part.add(j)
                    remaining.remove(j)
                    stack.append(j)
        tris=[t for t in triangles if t[0] in part]
        assert len(tris)==2*len(part)-4
        a,b,c=np.asarray(vs)[tris].transpose(1,0,2)
        volumes.append(float((a*np.cross(b,c)).sum()/6))
    assert min(volumes)>0 and len(volumes)==(6 if bolts else 1)
    print(path.name,'outward closed volumes',volumes,flush=True)
    assert all(0<=x<=1 for pair in data['vt'] for x in pair)
    a,b,c=np.asarray(vs)[triangles].transpose(1,0,2)
    assert (a*np.cross(b,c)).sum()>0
    tree=BVHTree.FromPolygons(vs,triangles,all_triangles=True)
    hits=[(i,j) for i,j in tree.overlap(tree) if i<j and set(triangles[i]).isdisjoint(triangles[j])]
    assert not hits, (len(hits),hits[:10],[[vs[k] for k in triangles[h]] for h in hits[0]])
    if bolts:
        assert (0,.92,0) in vs and (0,-.58,0) in vs
        assert np.allclose(np.ptp(vs,axis=0),(.38,1.5,.03))
    else:
        assert (0,.11,.025) in vs and (0,-.11,.025) in vs
    print('Checked OBJ:',len(triangles),'triangles. XYZ and UV bounds:',
          [(min(axis),max(axis)) for k in ('v','vt') for axis in zip(*data[k])],flush=True)

def material(obj,atlas,bolts):
    mat=bpy.data.materials.new(obj.name+' | painted')
    nodes=mat.node_tree.nodes
    nodes.clear()
    tex=nodes.new('ShaderNodeTexImage')
    tex.location=(-410,0)
    tex.image=atlas
    tex.interpolation='Linear'
    tex.extension='EXTEND'
    diffuse=nodes.new('ShaderNodeEmission' if bolts else 'ShaderNodeBsdfDiffuse')
    diffuse.location=(-60,0)
    out=nodes.new('ShaderNodeOutputMaterial')
    out.location=(160,0)
    mat.node_tree.links.new(tex.outputs['Color'],diffuse.inputs['Color'])
    mat.node_tree.links.new(diffuse.outputs[0],out.inputs['Surface'])
    nodes.active=tex
    obj.data.materials.append(mat)

def studio():
    scene=bpy.context.scene
    scene.render.engine='CYCLES'
    scene.cycles.device='CPU'
    scene.cycles.samples=12
    scene.cycles.use_denoising=True
    scene.cycles.max_bounces=1
    scene.cycles.diffuse_bounces=1
    scene.render.resolution_x=scene.render.resolution_y=1024
    scene.render.resolution_percentage=100
    scene.render.image_settings.file_format='PNG'
    scene.render.image_settings.color_mode='RGB'
    scene.render.image_settings.color_depth='8'
    scene.render.film_transparent=False
    scene.render.use_file_extension=True
    scene.view_settings.view_transform='Standard'
    scene.view_settings.look='None'
    scene.view_settings.exposure=0
    scene.render.dither_intensity=0
    world=scene.world=bpy.data.worlds.new('Neutral sweep')
    tree=world.node_tree
    back=tree.nodes.get('Background')
    mix=tree.nodes.new('ShaderNodeMixRGB')
    mix.inputs[1].default_value=(.51,.535,.58,1)
    mix.inputs[2].default_value=(.195,.195,.195,1)
    mix.location=(-400,180)
    ray=tree.nodes.new('ShaderNodeLightPath')
    ray.location=(-680,180)
    tree.links.new(ray.outputs['Is Camera Ray'],mix.inputs[0])
    tree.links.new(mix.outputs[0],back.inputs[0])
    tools=bpy.data.collections.new('Preview lights and camera')
    scene.collection.children.link(tools)
    def sun(name,point,energy,color,angle):
        lamp=bpy.data.lights.new(name,'SUN')
        lamp.energy=energy
        lamp.angle=math.radians(angle)
        lamp.color=color
        ob=bpy.data.objects.new(name,lamp)
        tools.objects.link(ob)
        ob.rotation_euler=Vector(point).to_track_quat('Z','Y').to_euler()
    sun('Key',(-.59,.72,1),2.09,(1,.963,.917),14)
    sun('Edge',(.78,.46,-.54),1.85,(.79,.9,1),18)
    cam=bpy.data.cameras.new('Orthographic')
    scene.camera=bpy.data.objects.new('Showcase',cam)
    tools.objects.link(scene.camera)
    cam.type='ORTHO'
    cam.clip_start=.01
    cam.clip_end=100
    tools.hide_select=True
    for ob in tools.objects:
        ob.hide_set(True)
    return scene

def frame(scene,name,center,span,view,roll):
    from mathutils import Matrix, Quaternion
    cam=scene.camera
    n=Vector(view).normalized()
    cam.location=Vector((0,center,0))+n*4
    cam.rotation_mode='QUATERNION'
    right=Vector((0,1,0)).cross(n).normalized()
    axes=Matrix((right,n.cross(right),n)).transposed()
    cam.rotation_quaternion=axes.to_quaternion() @ Quaternion((0,0,1),math.radians(roll))
    cam.data.ortho_scale=span
    scene.render.filepath=str(ROOT/('preview_'+name+'.png'))

def main():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.context.preferences.filepaths.save_version=0
    bpy.context.preferences.filepaths.file_preview_type='NONE'
    tex=ROOT/'keraunos.png'
    write_texture(tex)
    atlas=bpy.data.images.load(str(tex))
    atlas.colorspace_settings.name='sRGB'
    atlas.pack()
    atlas.filepath='//keraunos.png'
    for bolts,name in enumerate(('Keraunos','Keraunos_Bolts')):
        obj=build(name,bolts)
        path=ROOT/(name.lower()+'.obj')
        write_obj(path,name)
        verify_obj(path,bolts)
        material(obj,atlas,bolts)
    scene=studio()
    for screen in bpy.data.screens:
        for area in screen.areas:
            if area.type=='VIEW_3D':
                space=area.spaces.active
                space.shading.type='SOLID'
                space.shading.light='FLAT'
                space.shading.color_type='TEXTURE'
                space.overlay.show_overlays=False
                view=space.region_3d
                view.view_rotation=(1,0,0,0)
                view.view_perspective='ORTHO'
                view.view_location=(0,.17,0)
                view.view_distance=2.5
    shots=[
        ('front',.17,1.65,(0,0,1),0),
        ('angle',.17,1.21,(.76,-.34,1),44),
        ('grip',0,.608,(.22,.13,1),0)]
    frame(scene,*shots[0])
    scene.render.filepath='//preview_front.png'
    bpy.ops.wm.save_as_mainfile(filepath=str(ROOT/'keraunos.blend'),relative_remap=False)
    for shot in shots:
        frame(scene,*shot)
        bpy.ops.render.render(write_still=True)

if __name__=='__main__':
    main()



