"""Triaina | Build with blender -b -P build_triaina.py"""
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
SUN,GOLD,HONEY,AMBER,BRONZE,INK,DEEP,TEAL,FOAM,ICE,AQUA,SEA,FLASH = range(13)
ramps=[
 ('f2a339','ffe790','fffad4','ffd663'),
 ('ce7017','ffc537','fff29a','eda026'),
 ('ae5111','ec9122','ffce52','cd6816'),
 ('884012','c56612','f69b24','ae4e0c'),
 ('49201a','7e3814','b35d18','652815'),
 ('051829','082337','0c3c50','062435'),
 ('092e41','0d4555','146071','093a4d'),
 ('12525f','237e80','36a29e','176870'),
 ('208687','40b3ac','70d8c6','2a979a'),
 ('00cee6','37ffff','90ffff','1deffb'),
 ('0085ac','00cadd','24fafa','00add2'),
 ('004779','007ca4','00b5d4','006795'),
 ('7bffff','e7ffff','ffffff','dbffff')]

def write_texture(path):
    # Shared trim strips. Extend the end colours through the gutters.
    rgba=np.full((256,256,4),255,dtype=np.uint8)
    for i,colors in enumerate(ramps):
        t=np.clip((np.arange(256)+.5-8)/240,0,1)
        stops=[0,.37,.66,1]
        for k,values in enumerate(zip(*(bytes.fromhex(c) for c in colors))):
            rgba[i*19:(i+1)*19,:,k]=np.rint(np.interp(t,stops,values))
    rgba[247:]=rgba[246]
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
    u=8+240*(lo+(hi-lo)*norm(p))
    v=19*style+5+9*norm(q)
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

def strip(a,b,styles,span=(.02,.98)):
    # Continuous lengthwise reflections across the two triangles of a facet.
    for j,style in enumerate(styles):
        l,h=span
        v=19*style+5
        u,w=8+240*l,8+240*h
        panel([a[j],a[j+1],b[j+1],b[j]],uv=[(u,v),(u,v+9),(w,v+9),(w,v)])

def quarter(y,r,z=None):
    z=z or r
    return [(0,y,z),(.72*r,y,.72*z),(r,y,0)]

def shaft():
    last=quarter(-750,12)
    panel(last,AMBER)
    panel([last[0],last[2],(0,-750,0)],BRONZE)
    for y,r,c in [
        (-732,32,GOLD),(-718,37,HONEY),(-712,37,SUN),(-708,32,AMBER),
        (-702,32,INK),(-697,34,SUN),(-689,34,GOLD),(-685,29,AMBER),
        (-648,29,TEAL),(-643,32,SUN),(-634,32,GOLD),(-631,29,BRONZE),
        (-157,29,TEAL),(-154,33,SUN),(-140,33,GOLD),(-137,30,AMBER),
        (137,30,DEEP),(140,33,SUN),(154,33,GOLD),(157,29,AMBER),
        (581,29,TEAL),(584,32,SUN),(594,32,GOLD),(597,29,AMBER),
        (637,29,TEAL),(642,35,SUN),(652,35,GOLD),(656,32,BRONZE),
        (662,32,INK),(668,41,SUN),(686,41,GOLD),(693,36,AMBER)]:
        row=quarter(y,r)
        styles={TEAL:[FOAM,DEEP],DEEP:[TEAL,DEEP],GOLD:[GOLD,HONEY]}.get(c,[c,c])
        strip(last,row,styles)
        last=row
    return last

def section(c,y,dx,dy,r):
    return [(c+t*dx,y+t*dy,r*h) for t,h in
            [(-1,0),(-.72,.72),(0,1),(.72,.72),(1,0)]]

def tine(last,c,tip,central):
    # On the centre tine only the positive X half is needed.
    def cut(y,w,r):
        row=section(c,y,w,0,r)
        return row[2:] if central else row
    def connect(row,colors,span=(.02,.98)):
        nonlocal last
        strip(last,row,colors[2:] if central else colors,span)
        last=row
    body=[SUN,GOLD,HONEY,GOLD]
    connect(cut(846,20 if central else 18,18),body,(.04,.35))
    connect(cut(tip-94,16,15),body,(.35,.99))
    # The undercut returns to a swept barb on either side of the ridge.
    row=[(c+t*43,tip-114,0) if abs(t)==1 else
         (c+t*43,tip-80-17*abs(t),h) for t,h in
         [(-1,0),(-.71,8),(0,21),(.71,8),(1,0)]]
    connect(row[2:] if central else row,[AMBER,GOLD,HONEY,AMBER])
    for j,(a,b) in enumerate(zip(last,last[1:])):
        color=[SUN,GOLD,HONEY,SUN][j+2*central]
        v=19*color+5
        panel([a,b,(c,tip,0)],uv=[(9,v),(9,v+9),(246,v+4)])

def quadrant():
    foot=shaft()
    # A rising arm, with mitered cross sections from the socket to the tine.
    wing=section(62,753,0,-28,24)
    last=wing
    for j,(x,y,w,h,z) in enumerate([
            (105,761,8,-25,22),(138,782,17,-15,20),
            (157,814,20,-6,19),(163,833,19,0,18)]):
        row=section(x,y,w,h,z)
        strip(last,row,[SUN,GOLD,HONEY,AMBER],[(.06,.42),(.42,.66),(.66,.82),(.82,.99)][j])
        last=row
    tine(last,163,1080,False)
    root=quarter(811,25,21)
    tine(root,0,1150,True)
    # Shoulder facets frame a recessed cyan lozenge on each face.
    outer=foot+wing[::-1]+root[::-1]
    bevel=[(0,699,38),(22,705,34),(32,713,27),(54,732,22),
           (56,740,27),(59,753,29),(56,766,27),(54,775,22),
           (23,800,23),(15,805,28),(0,809,29)]
    strip(outer,bevel,[GOLD,HONEY,AMBER,HONEY,HONEY,GOLD,GOLD,SUN,SUN,SUN],(.18,.55))
    outline=[(0,700),(16,715),(27,726),(39,738),(46,745),(54,753),
             (46,761),(39,768),(27,780),(16,791),(0,806)]
    last=bevel
    for scale,z,colors in [
        (.84,34,[HONEY,GOLD]),(.76,30,[BRONZE,AMBER]),
        (.66,32,[INK,DEEP]),(.58,39,[GOLD,SUN]),(.51,36,[BRONZE,AMBER]),
        (.35,47,[SEA,ICE])]:
        row=[(x*scale,753+(y-753)*scale,z) for x,y in outline]
        strip(last,row,[colors[0]]*5+[colors[1]]*5)
        last=row
    for i,(a,b) in enumerate(zip(last,last[1:])):
        panel([a,b,(0,753,51)], [ICE,AQUA,AQUA,AQUA,SEA,SEA,AQUA,AQUA,ICE,ICE][i])

def handle():
    quadrant()
    base=list(faces)
    for s,d in [(-1,1),(1,-1),(-1,-1)]:
        for ids,uv in base:
            points=[(s*x*1000,y*1000,d*z*1000) for x,y,z in (verts[i] for i in ids)]
            panel(points,uv=uv.copy())
    # One glint on the upper left of each gem.
    for ids,uv in faces:
        x,y,z=np.mean([verts[i] for i in ids],axis=0)
        if x*z<0 and .761<y<.771 and abs(z)>.043 and abs(x)>.009:
            uv[:]=[(u,v%19+19*FLASH) for u,v in uv]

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

def build(name):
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
        f.write(f'# Triaina | +Y toward centre point | 1 block per unit | triaina.png\no {name}\n')
        for code,values in [('v',verts),('vt',tex),('vn',normals)]:
            for row in values:
                f.write(code+' '+' '.join('%.9f'%v for v in row)+'\n')
        f.write('s off\n'+'\n'.join(polygons)+'\n')


def verify_obj(path):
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
    assert 400<=len(triangles)<=2000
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
    assert min(volumes)>0 and len(volumes)==1
    print(path.name,'outward closed volumes',volumes,flush=True)
    assert all(0<=x<=1 for pair in data['vt'] for x in pair)
    a,b,c=np.asarray(vs)[triangles].transpose(1,0,2)
    assert (a*np.cross(b,c)).sum()>0
    tree=BVHTree.FromPolygons(vs,triangles,all_triangles=True)
    hits=[(i,j) for i,j in tree.overlap(tree) if i<j and set(triangles[i]).isdisjoint(triangles[j])]
    assert not hits, (len(hits),hits[:10],[[vs[k] for k in triangles[h]] for h in hits[0]])
    assert (0,1.15,0) in vs and (0,-.75,0) in vs
    assert np.allclose(np.ptp(vs,axis=0),(.412,1.9,.102))
    print('Checked OBJ:',len(triangles),'triangles. XYZ and UV bounds:',
          [(min(axis),max(axis)) for k in ('v','vt') for axis in zip(*data[k])],flush=True)

def material(obj,atlas):
    mat=bpy.data.materials.new(obj.name+' | painted')
    nodes=mat.node_tree.nodes
    nodes.clear()
    tex=nodes.new('ShaderNodeTexImage')
    tex.location=(-410,0)
    tex.image=atlas
    tex.interpolation='Linear'
    tex.extension='EXTEND'
    diffuse=nodes.new('ShaderNodeBsdfDiffuse')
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
    tex=ROOT/'triaina.png'
    write_texture(tex)
    atlas=bpy.data.images.load(str(tex))
    atlas.colorspace_settings.name='sRGB'
    atlas.pack()
    atlas.filepath='//triaina.png'
    obj=build('Triaina')
    path=ROOT/'triaina.obj'
    write_obj(path,obj.name)
    verify_obj(path)
    material(obj,atlas)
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
                view.view_location=(0,.20,0)
                view.view_distance=2.5
    shots=[
        ('front',.20,2.09,(0,0,1),0),
        ('angle',.225,1.69,(.76,-.34,1),44),
        ('head',.873,.619,(.23,.12,1),0)]
    frame(scene,*shots[0])
    scene.render.filepath='//preview_front.png'
    bpy.ops.wm.save_as_mainfile(filepath=str(ROOT/'triaina.blend'),relative_remap=False)
    for shot in shots:
        frame(scene,*shot)
        bpy.ops.render.render(write_still=True)

if __name__=='__main__':
    main()
