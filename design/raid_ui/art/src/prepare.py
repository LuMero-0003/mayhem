from PIL import Image, ImageDraw
import numpy as np
from pathlib import Path
import os
os.chdir(Path(__file__).parent)
names='knight gladiator assassin blood_knight brawler destroyer lancer captain marksman elementalist chronomancer priest summoner engineer'.split()
cards=Image.open('raw0.png')
icons=Image.open('raw1.png')
N=Image.Resampling.NEAREST
def reduce(im,n,mask=None):
    a=np.array(im.convert('RGB')).astype('f')
    if mask is None:mask=np.ones(a.shape[:2],bool)
    p=a[mask]
    rng=np.random.default_rng(82)
    centers=[p[p.sum(1).argmin()],p[p.sum(1).argmax()]]
    d=np.full(len(p),1e8)
    for j in range(n-2):
        if not j:d=np.minimum(d,((p-centers[0])**2).sum(1))
        d=np.minimum(d,((p-centers[-1])**2).sum(1))
        centers.append(p[rng.choice(len(p),p=d/d.sum())])
    c=np.array(centers)
    for j in range(14):
        ids=(np.sum(c*c,1)-2*p@c.T).argmin(1)
        for k in range(n):
            q=p[ids==k]
            if len(q):c[k]=q.mean(0)
    a[mask]=c[ids]
    if mask.all():
        b=np.pad(a,((1,1),(1,1),(0,0)),mode='edge')
        near=np.stack([b[y:y+92,x:x+116] for x,y in [(0,1),(2,1),(1,0),(1,2)]])
        stray=(((near==near[0]).all(3)).all(0)) & (np.abs(a-near[0]).max(2)<85)
        a[stray]=near[0][stray]
    return Image.fromarray(a.round().astype('uint8'))
for i,name in enumerate(names):
    j=[*range(12),14,13][i]
    y,x=divmod(j,4)
    l,r=[2,431,861,1290][x],[427,857,1286,1715][x]
    t,b=[2,241,474,694][y],[237,470,690,914][y]
    left,right=[(1,14),(0,20),(0,16),(5,6),(12,59),(1,13),(0,0),(0,0),(0,20),(9,3),(7,11),(21,7),(8,20),(0,19)][i]
    im=reduce(cards.crop((l+left,t,r-right,b)).resize((116,92),N),26)
    d=ImageDraw.Draw(im)
    if i==4:
        d.polygon([(54,29),(59,29),(57,40),(53,38)],im.getpixel((59,38)))
    if i==8:
        d.line([(49,58),(72,91)],'#ac9150')
        d.line([(60,15),(74,1)],'#ba9e58')
    if i==10:
        for path in [[(24,14),(26,18),(23,20),(29,23),(28,26)],[(96,23),(91,26),(93,28),(87,31),(88,35)],[(68,1),(66,5),(69,7),(65,11)]]:
            d.line([(x+1,y) for x,y in path],'#d396fc')
            d.line(path,'#1d0833',2)
    if i==5:
        d.line([(67,87),(62,89),(56,88),(52,91)],'#26100c',2)
        d.line([(88,86),(92,88),(99,87),(103,91)],'#26100c',2)
    im.save('../job_'+name+'.png')
    y,x=divmod(i,4)
    tile=icons.crop((314*x,314*y,314*x+314,314*y+314))
    bb=tile.getchannel('A').point(lambda v:255 if v>135 else 0).getbbox()
    tile=tile.crop(bb)
    w,h=[round(v*22/max(tile.size)) for v in tile.size]
    tile=tile.resize((w,h),N)
    m=np.array(tile)[:,:,3]>115
    tile=reduce(tile,12,m).convert('RGBA')
    tile.putalpha(Image.fromarray(m.astype('uint8')*255))
    out=Image.new('RGBA',(24,24))
    out.paste(tile,((25-w)//2,(25-h)//2))
    d=ImageDraw.Draw(out)
    if i==8:
        for y in range(24):
            for x in range(24):
                if x+y>=25:out.putpixel((x,y),(0,0,0,0))
        out=Image.new('RGBA',(24,24))
        d=ImageDraw.Draw(out)
        arc=[(3,21),(4,15),(5,13),(13,5),(15,4),(20,3),(21,2)]
        d.line(arc,'#185421',3)
        d.line(arc,'#84d738')
        d.line([(5,15),(6,13),(13,6),(15,5)],'#ffdb72')
        d.polygon([(6,12),(2,9),(5,9),(7,10),(8,12)],'#64c333')
        d.polygon([(10,8),(9,4),(11,6),(11,8)],'#80e841')
        d.line([(8,11),(11,8)],'#845123',2)
        d.line([(3,22),(21,1)],'#87602c')
        d.line([(3,21),(21,1)],'#e7c269')
    if i==10:
        for x,y in [(11,4),(11,18),(4,11),(18,11)]:
            d.rectangle((x,y,x+1,y+1),'#322053')
    a=np.array(out)
    m=a[:,:,3]>0
    adj=sum(np.roll(m.astype(int),v,axis=ax) for v in [-1,1] for ax in [0,1])
    diag=sum(np.roll(m.astype(int),(v,u),axis=(0,1)) for v in [-1,1] for u in [-1,1])
    a[(adj+diag)==0]=0
    if i in (1,2,3,4,5,6,7,8,9,12,13):
        light=m & (a[:,:,:3].max(2)>62)
        edge=sum(np.roll(light.astype(int),v,axis=ax) for v in [-1,1] for ax in [0,1])
        a[(edge>0)&~m]=[16,10,24,255]
    a[a[:,:,3]==0]=0
    out=Image.fromarray(a)
    out.save('../emblem_'+name+'.png')
def sheet(start,count,cols,z,file):
    buf=Image.new('RGB',(cols*152+4,((count+cols-1)//cols)*96+4),'#181822')
    for k,name in enumerate(names[start:start+count]):
        x,y=4+k%cols*152,4+k//cols*96
        a=Image.open('../job_'+name+'.png')
        e=Image.open('../emblem_'+name+'.png')
        assert a.size==(116,92) and a.mode=='RGB' and e.size==(24,24) and set(np.unique(np.array(e)[:,:,3]))=={0,255}
        buf.paste(a,(x,y))
        buf.paste('#494451',(x+118,y,x+148,y+92))
        buf.paste(e,(x+121,y+34),e)
    buf.resize((buf.width*z,buf.height*z),N).save(file+'.png')
sheet(0,14,2,3,'contact_sheet')
for j in range(2):sheet(j*8,8-2*j,2,4,'proof'+str(j))

