"""Run in PowerShell after dot-sourcing moss_env.ps1 and setting $env:ACE_EXE=$ace.
python gen_ender_dragon_sfx.py [dragon_step c1 [--fresh]]  | --sources | --render
NumPy, Pillow, libsndfile. No service management."""
import argparse, json, os, subprocess, sys, re, math
from pathlib import Path
import numpy as np
OUT=Path(__file__).resolve().parents[1]/'build/sfx_candidates/ender_dragon'
RAW=OUT/'raw'
RAW.mkdir(exist_ok=True,parents=True)
cli=argparse.ArgumentParser(description=__doc__)
cli.add_argument('--variant',type=int)
cli.add_argument('name',nargs='?')
cli.add_argument('candidate',nargs='?',choices=['c1','c2','c3'])
for flag in ['sources','render','fresh']:
    cli.add_argument('--'+flag,action='store_true')
args=cli.parse_args()
# duration, sync, target LUFS, variants, caption, source
data="""dragon_step|.5|0|-29|4|거대한 발이 바닥을 딛고 발톱이 짧게 긁힌다|One giant clawed paw plants on hard ground, soft dense pad thump and brief talon scrape
dragon_claw|.6|0|-22|3|앞발로 공기와 갑옷을 단숨에 찢는다|One broad ripping slash of hooked talons through hide armor with a fast slicing swish
dragon_inhale|1|end|-23|1|거대한 목으로 숨을 당기며 수정에 힘을 모은다|Deep beast sucking air into a vast throat with thick crystal friction swelling to a sudden cutoff
dragon_inhale_2|.6|end|-22|1|두 목이 시차를 두고 급히 숨을 빨아들인다|Urgent raspy predator gasp inward through a constricted gullet building sharply
dragon_breath|2|0|-19|1|산성 가스 한 줄기를 1.5초 뿜고 압력이 빠진다|Sudden forceful sustained acidic vapor jet with guttural throat rumble, continuous pressurized wet hiss receding
dragon_breath_2|2|0|-18|1|두 머리가 거친 가스를 양옆으로 뿜는다|Violent onset of uninterrupted corrosive gas spray, deep animal snarl through a turbulent wet torrent
dragon_rush_ready|.9|end|-23|1|날개를 펴고 몸을 낮추며 으르렁거린다|Low coiling animal growl rising in tension as thick leathery wings unfurl
dragon_rush|1.3|0|-20|1|날개 바람과 비늘이 빠르게 스쳐 지나간다|Immediate powerful blast of air rushing over tight leather wings and scraping scales speeding past
dragon_rush_hit|.6|0|-18|1|흑요석 갑주가 몸에 정면으로 부딪힌다|Single blunt collision of a massive obsidian breastplate with a heavy padded body, deep compact crunch
dragon_wingbeat_ready|1.1|end|-23|1|가죽 날개를 높이 들며 공기를 끌어당긴다|Enormous leather membrane stretching taut slowly lifting with mounting inward airflow
dragon_wingbeat|1.3|0|-19|1|날개를 내려쳐 공기를 밀어내고 돌풍을 남긴다|One enormous leather wing downstroke compresses air with a deep whump then a rolling gust
dragon_reflect|.35|0|-29|1|화살이 단단한 비늘에 맞아 튕긴다|One arrowhead glances sharply off thick glassy scales, short hard deflection
crystal_cast|1.2|-|-22|1|짧은 울음에 맞춰 공중에서 수정이 맺힌다|A brief throaty animal call as dense quartz needles crystallize in midair with brittle crackling
crystal_land|1.2|0|-20|1|굵은 수정 기둥이 바닥에 박혀 울린다|A massive quartz spike embeds into hard ground with a heavy thump and thick fractured glass resonance
crystal_hit|.35|0|-25|3|타격에 수정 내부로 짧은 금이 번진다|One hard strike cracks a thick quartz face, tight dry fissure snap
crystal_break|1|0|-19|1|수정이 크게 깨지며 갇힌 기운이 빠져나간다|One large brittle crystal shatters cleanly releasing a rushing pressure hiss and scattering fragments
crystal_beam|.9|0|-21|1|수정 사이에 광선이 팽팽하게 걸린다|Instant taut surge of electrical plasma arcing between quartz surfaces, coarse wideband fizz without tones
dragon_topple|1.8|.5|-19|1|고통스러운 울음 뒤 거구가 쓰러지고 비늘이 부딪힌다|One colossal scaled animal torso collapses heavily onto the floor with scales rattling to rest
dragon_takeoff|2.2|0|-19|1|날개가 폭풍을 일으키고 하늘로 멀어진다|Single titanic leather wing thrust launches upward, a sweeping storm of air uproots loose debris and recedes
dragon_flyby|2|.4|-20|1|머리 위를 가로지르며 가스를 쏘고 멀어진다|A monstrous winged beast swoops overhead spraying corrosive vapor with Doppler wind receding into distance
dragon_dive|2.2|1.2|-18|1|바람과 포효가 다가오다 바닥을 내리찍는다|One devastating ground slam of a plunging armored beast, deep crushing body impact and scales settling
dragon_land|.9|0|-24|1|무게를 받아 내며 차분히 착지한다|A huge four legged creature settles gently onto padded feet together, one muted weighty landing
dragon_hurt|.5|0|-28|4|공격을 맞고 낮게 신음한다|One short low wounded predator grunt from deep in the chest
core_hum|4|-|-33|1|갈라진 가슴에서 수정이 낮게 출렁인다|Continuous low undulating hollow resonance of air inside a huge cracked crystal, steady soft uneven rumble, unpitched
scene_intro|5.5|-|-26|1|공허의 바람과 봉인 사슬 너머로 잠든 용과 등 수정이 드러난다|
scene_unseal|3.7|.8|-21|1|사슬이 끊어지고 몸을 일으킨 용이 처음 포효한다|
scene_shift_2|4|0|-20|1|충격파와 함께 목이 갈라지며 포효가 두 갈래로 갈린다|
scene_boss_defeat|5.5|2.2|-22|1|앞다리가 꺾이고 몸이 무너지며 수정이 흩어진다|
scene_boss_win|5|.7|-21|1|거친 숨 뒤 날개를 펼치고 길게 포효한다|"""
spec={}
for line in data.splitlines():
    n,d,t,v,k,label,p=line.split('|')
    spec[n]=(float(d),None if t=='-' else float(d) if t=='end' else float(t),int(v),int(k),label,p)
extra=dict(wind=(6,'Dark sustained wind curling slowly through a vast empty cavity'),
    chain=(3,'Heavy interlocked iron chain links dragging against each other and tightening under tension'),
    snap=(2,'A bundle of thick strained iron chains ruptures at once with a sharp heavy snap and links whipping away'),
    air=(3,'One slow massive sleeping animal breath, heavy nostril airflow and soft throat flutter'),
    roar=(4,'A single long sustained commanding roar from a gigantic reptilian predator, deep chest vibration and ragged throat'),
    rasp=(4,'Long hoarse furious bellow from a huge second reptile, tearing raspy upper throat and animal snarl'),
    split=(2,'A vast armored hide splits open, tearing sinews and thick quartz spines splinter in a spreading crack'),
    shards=(2,'Tiny scattered quartz shards sliding and skittering away in a faint irregular cascade'),
    pain=(1,'One anguished cry of a massive injured beast, strained guttural yowl'))
styles=['muscular weight and hide flex','dense volcanic glass plates grinding and raw quartz vibration','hollow suction and dark air pressure swallowed inward']
def key(n,c,j=1):
    return f'{n}_c{c}'+(f'_{j}' if n in spec and spec[n][3]>1 else '')
def sources():
    for i,n in enumerate(list(spec)+list(extra)):
        if n in spec:
            d,t,v,k,label,p=spec[n]
            if not p: continue
            seconds=6 if n=='core_hum' else math.ceil(d)
        else:
            seconds,p=extra[n]
            k=1
        for c in range(1,4):
            for j in range(1,k+1):
                detail=['',', coarse and abrupt',', compressed and muffled',', rough trailing friction'][j-1]
                prompt=p+', '+styles[c-1]+detail+', close dry single contact, no repeats, speech or music.'
                if k==1: prompt=p+', '+styles[c-1]+', isolated dry natural decay, no beats, bells, beeps, gunfire, speech or music.'
                if key(n,c,j)=='crystal_hit_c3_1':
                    prompt='A single short hairline fracture snaps inside thick quartz under pressure, one compact dry tick, hollow air sucked inward in a smooth dying resonance, no second contact, no echoes, no music or speech.'
                yield n,c,key(n,c,j),prompt,seconds,83100+i*100+c*10-10+j
if args.candidate and not args.name:cli.error('missing name')
if args.name and args.name not in spec: cli.error('unknown name')
def selected(n,c):
    return (not args.name or n==args.name) and (not args.candidate or args.candidate==f'c{c}')
def generate():
    assert os.environ.get('ACEMUSIC_HOST')=='http://127.0.0.1:23841'
    for n,c,id,p,s,seed in sources():
        path=RAW/(id+'.wav')
        if args.variant and selected(n,c) and id!=key(n,c,args.variant):continue
        if path.exists() and not (args.fresh and selected(n,c)): continue
        if args.candidate and c!=int(args.candidate[-1]): continue
        if path.exists():
            idx=1
            while path.with_suffix(f'.{idx}.wav').exists():idx+=1
            path.rename(path.with_suffix(f'.{idx}.wav'))
            seed+=idx*10000
        print(id,flush=True)
        r=subprocess.run([os.environ['ACE_EXE'],'run',p,'--duration',str(s),'--seed',str(seed),'-o',str(path),'--json'],capture_output=True)
        if r.returncode or not path.is_file():
            sys.stderr.buffer.write(r.stdout+r.stderr)
            raise SystemExit(r.returncode or 1)
        reply=json.loads(r.stdout[r.stdout.index(b'{'):])
        assert reply['seed']==seed and Path(reply['file'])==path
        path.with_suffix('.json').write_text(json.dumps(reply),encoding='utf8')
if not args.render: generate()
if args.sources:sys.exit()

import ctypes as ct
from PIL import Image
from functools import lru_cache
R=44100
lib=ct.CDLL(os.environ.get('SNDFILE_DLL',r'C:\Program Files\Blender Foundation\Blender 5.2\blender.shared\sndfile.dll'))
ptr=ct.c_void_p
lib.sf_wchar_open.restype=ptr
lib.sf_strerror.restype=ct.c_char_p
def io(path,x=None):
    info=(ct.c_int*8)()
    if x is not None:
        x=np.ascontiguousarray(x,dtype='float64')
        info[2:5]=R,1 if x.ndim==1 else 2,0x200060
    f=ptr(lib.sf_wchar_open(str(path),16 if x is None else 32,info))
    if not f: raise RuntimeError(path,lib.sf_strerror(None))
    try:
        if x is None:
            assert info[2]==(48000 if path.suffix=='.wav' else R)
            if path.suffix=='.ogg': assert info[4]&0xffffff==0x200060
            a=np.empty((info[0],info[3]))
            assert lib.sf_readf_double(f,ptr(a.ctypes.data),ct.c_longlong(len(a)))==len(a)
            return a.squeeze()
        q=ct.c_double(.85)
        lib.sf_command(f,0x1300,ct.byref(q),8)
        assert lib.sf_writef_double(f,ptr(x.ctypes.data),ct.c_longlong(len(x)))==len(x)
    finally:lib.sf_close(f)
def rms(x):return np.sqrt(np.mean(x*x)+1e-20)
def db(x):return 20*np.log10(np.maximum(x,1e-10))
def frames(d):return round(d*R)
def fftfilter(x,lo,hi=16900,weight=False):
    length=1<<(len(x)+4095).bit_length()
    f=np.fft.rfftfreq(length,1/R)
    if weight:
        z=np.exp(-2j*np.pi*f/R)
        def section(hz,q,b):
            k=np.tan(np.pi*hz/R)
            return b(k,z,q)/((1+k/q+k*k)+2*(k*k-1)*z+(1-k/q+k*k)*z*z)
        h=10**(3.99984385397/20)
        g=section(1681.97445,.707175,lambda k,z,q:h*(1-z)**2+h**.4996668*k/q*(1-z*z)+k*k*(1+z)**2)
        k=np.tan(np.pi*38.13547/R)
        g*=section(38.13547,.500327,lambda k,z,q:(1-z)**2*(1+k/q+k*k))
    else:
        g=1/np.sqrt((1+(lo/np.maximum(f,.1))**10)*(1+(f/hi)**16))
        g[0]=0
    return np.fft.irfft(np.fft.rfft(x,length,axis=0)*g.reshape((-1,)+(1,)*(x.ndim-1)),axis=0)[:len(x)]
def loud(x):
    a=fftfilter(x,0,weight=True)**2
    if a.ndim==2:a=a.sum(1)
    if len(a)<17640:a=np.pad(a,(0,17640-len(a)))
    e=np.lib.stride_tricks.sliding_window_view(a,17640)[::4410].mean(1)
    e=e[e>10**(-69.309/10)]
    if not len(e): return -100
    return -.691+10*np.log10(e[e>=e.mean()*.1].mean())
def tp(x):
    m=np.max(abs(x))
    for a in x.reshape(len(x),-1).T:
        for frac in [.25,.5,.75]:
            t=np.arange(-20,21)+frac
            w=np.sinc(t)*np.kaiser(41,9)
            m=max(m,np.max(abs(np.convolve(a,w/w.sum(),'same'))))
    return db(m)
def energy(x,ms=10):
    e=x*x if x.ndim==1 else (x*x).mean(1)
    k=round(ms*R/1000)
    return np.sqrt(np.maximum(0,np.convolve(e,np.ones(k)/k,'same')))
@lru_cache(12)
def raw(id):
    a=io(RAW/(id+'.wav'))
    if a.ndim==2:a=a.mean(1)
    if rms(a)<1e-6:raise ValueError('silent '+id)
    # FFT resampling, zero guards of exactly 10 ms
    a=np.pad(a,(480,480))
    m=round(len(a)*147/160)
    return np.fft.irfft(np.fft.rfft(a)[:m//2+1],m)[441:-441]*147/160
def stretch(x,m):
    if m==len(x):return x
    return np.fft.irfft(np.fft.rfft(x),m)*m/len(x)
def edge(x):
    a=np.flatnonzero((abs(x) if x.ndim==1 else abs(x).max(1))>.001)
    return a[0]*1000/R,(len(x)-1-a[-1])*1000/R
def profile(x,points):
    return np.interp(np.arange(len(x))/R,*zip(*points))
def shape(x,points,depth=.65):
    # Control local dynamics with a smoothed 32 ms energy envelope.
    b=np.arange(0,len(x),220)
    a=np.sqrt(np.maximum(0,np.interp(b,np.arange(len(x)),energy(x,32)**2)))
    a=np.convolve(np.pad(a,(3,3),mode='edge'),np.hanning(7)/3,'valid')
    y=x/np.interp(np.arange(len(x)),b,np.maximum(a,a.max()*.035))**depth
    return y/rms(y)*profile(x,points)
def loop(x):
    m=4*R
    k=R//2
    a=stretch(x,m+k)
    b=a[k:].copy()
    t=np.linspace(0,np.pi/2,k)
    b[-k:]=b[-k:]*np.cos(t)+a[:k]*np.sin(t)
    u=np.arange(m)
    # Put boundary in a continuous, quiet region of similar energy.
    e=np.cumsum(np.r_[0,b*b,b*b])
    j=np.arange(R,3*R,23)
    v=np.abs(db(np.sqrt((e[j+8820]-e[j])/(e[j]-e[j-8820]+1e-14))))
    return np.roll(b,-int(j[np.argmin(v+abs(b[j]-b[j-1])/rms(b)+abs(b[j])/rms(b))]))
def mix(n,c,j):
    d,t,goal,k,label,p=spec[n]
    scene=n.startswith('scene')
    y=np.zeros((frames(d),2) if scene else frames(d))
    log=[]
    def add(src,start,dur,gain=1,mode='body',pan=0,idx=1,tail=None):
        id=key(src,c,idx)
        a=raw(id)
        x=fftfilter(a,125 if scene else 38,13000 if c==3 else 16600)
        if scene and mode in ('hit','bold'):
            x+=fftfilter(a,44,93)
        band=fftfilter(x,200,500)
        x+=band*min(3,max(.18,.23*rms(x)/rms(band)-1))
        env=energy(x)
        good=np.flatnonzero(env>env.max()*.035)
        left=max(0,good[0]-100)
        right=min(len(x),good[-1]+300)
        peak=int(env.argmax())
        m=frames(dur)
        if mode=='loop':
            z=loop(x[left:right])
        else:
            if mode in ('hit','soft','jet','gust','bold'):
                left=max(0,peak-frames(.012))
            if right-left<frames(.04):right=min(len(x),left+frames(.12))
            z=x[left:right]
            # Preserve transients. Extend sparse material with overlapping decay.
            if len(z)<m*.7 and len(z)>500 and mode in ('jet','gust','rise','body','wind','bold'):
                base=z.copy()
                while len(z)<m*.75:
                    h=min(len(base)//3,frames(.075))
                    w=np.linspace(0,1,h)
                    part=base[len(base)//3:]
                    z=np.r_[z[:-h],z[-h:]*(1-w)+part[:h]*w,part[h:]]
            if len(z)>m*1.35 and mode in ('hit','soft'):z=z[:m]
            if src=='core_hum' and len(z)>m:
                offset=(len(z)-m)*idx//(k+1)
                left+=offset
                z=z[offset:offset+m]
            right=left+min(len(z),right-left)
            if src=='crystal_hit':
                z=z[:m]
                if len(z)<m:z=np.pad(z,(0,m-len(z)))
            elif mode=='hit' and len(z)<m*.72:
                # Keep the first 24 ms in real time, expand the decay only.
                fixed=min(frames(.024),len(z)//3)
                z=np.interp(np.r_[np.arange(fixed),np.linspace(fixed,len(z)-1,m-fixed)],np.arange(len(z)),z)
            else:z=stretch(z,m)
            if scene and mode not in ('hit','bold'):z=fftfilter(z,125)
            if src=='crystal_hit':
                points=[(0,1),(.018,1),(.032,.24),(.065,.08),(dur,.02)]
            elif mode in ('jet','gust','bold'):
                end=tail or dur*.72
                points=[(0,1.35),(.022,1.28),(.055,.72),(end,.67),(dur,.04)]
            elif mode in ('hit','soft'):
                points=[(0,1),(.018,1),(.045,.54),(dur*.52,.28),(dur,.082)]
            elif mode=='rise':
                points=[(0,.13),(dur*.65,.54),(dur-.028,1),(dur,1)]
            else:points=[(0,.45),(dur*.15,.86),(tail or dur*.7,.8),(dur,.09)]
            z=shape(z,points,.82 if mode in ('jet','rise','bold') else .5)
            if scene and mode in ('hit','bold'):
                z+=(fftfilter(z,125)-z)*profile(z,[(0,0),(.075,0),(.14,1)])
            z*=profile(z,[(0,0),(.0008 if mode!='wind' else .018,1),(dur-(.003 if mode=='rise' else min(.009,dur*.025)),1),(dur,0)])
        log.append(f'{id} [{left/ R:.3f}–{right/R:.3f}] → {start:g}s +{dur:g}s ×{gain:g} {mode} pan {pan:g}')
        z=z*gain
        if scene:z=z[:,None]*np.sqrt([1-pan,1+pan])
        i=frames(start)
        y[i:i+m]+=z[:len(y)-i]
    def wide(src,s,l,g):
        add(src,s,l,g,'wind',-.64)
        add(src,s+.019,l-.019,g*.8,'wind',.68)
    if n=='scene_intro':
        wide('wind',0,5.5,.34)
        add('chain',0,2.6,.24)
        add('air',2.6,2.9,1)
        add('core_hum',4,1.5,.32)
    elif n=='scene_unseal':
        add('chain',0,.8,.55,'rise')
        add('snap',.8,1.05,1.65,'hit')
        wide('shards',.82,.65,.14)
        add('dragon_wingbeat_ready',1,.7,.55)
        add('roar',1.7,2,.83,tail=1.4)
    elif n=='scene_shift_2':
        add('crystal_break',0,1.2,1.6,'hit')
        add('dragon_wingbeat',0,1.1,1,'hit')
        add('split',0,1.2,.68)
        wide('shards',.04,1.16,.25)
        add('roar',.4,3.6,.8,tail=3)
        add('rasp',1.19,2.81,.62,tail=2.21)
    elif n=='scene_boss_defeat':
        wide('wind',0,5.5,.12)
        add('dragon_land',.3,.7,.86,'hit')
        add('air',.5,1.5,.56)
        add('dragon_topple',2.2,1.6,1.65,'hit')
        add('core_hum',2.5,2,.52)
        wide('shards',4.5,1,.43)
    elif n=='scene_boss_win':
        add('air',0,.7,.58)
        add('dragon_wingbeat_ready',.7,1.2,.86,'hit')
        add('roar',.7,4.3,1,'bold',tail=2.9)
        wide('wind',.7,4.3,.32)
    elif n=='core_hum':add(n,0,d,1,'loop')
    elif n=='crystal_hit':
        add(n,0,.096,1,'hit',idx=j)
        add('core_hum',.005,d-.005,.14,'body',idx=j)
    elif n=='dragon_topple':
        add('pain',0,.64,.6)
        add(n,.5,1.3,1,'hit')
    elif n=='dragon_dive':
        add('wind',0,1.25,.46,'rise')
        add('roar',0,1.2,.55,'rise')
        add(n,1.2,1,1,'hit')
    elif n=='dragon_flyby':
        add(n,0,2,.76)
        add('dragon_breath',0,.84,.4,'jet')
        add('dragon_rush',.4,1.6,.8,'gust',tail=.4)
    elif t==d:
        add(n,0,d,1,'rise')
        if 'inhale' in n:add('core_hum',0,d,.26,'rise')
        if n.endswith('_2'):add('dragon_inhale',.093,d-.093,.7,'rise')
    elif 'breath' in n:
        add(n,0,d,1,'jet',tail=1.5)
        add('roar',0,1.65,.3)
        if n.endswith('_2'):
            add('rasp',.08,1.7,.38)
            add('dragon_breath',.043,d-.043,.52,'jet',tail=1.457)
    elif n in ('dragon_rush','dragon_takeoff','dragon_wingbeat'):
        add(n,0,d,1,'gust',tail={'dragon_rush':.9,'dragon_takeoff':1,'dragon_wingbeat':.44}[n])
        add('wind',0,d,.34)
    else:add(n,0,d,1,'hit' if t==0 else 'body',idx=j)
    return y,log

def graph(path,a):
    if a.ndim==2:a=a.mean(1)
    bands=np.geomspace(55,18000,145)
    z=np.lib.stride_tricks.sliding_window_view(np.pad(a,1024),2048)[np.linspace(0,len(a),560).astype(int)]
    v=db(abs(np.fft.rfft(z*np.hanning(2048)))/512)
    m=np.array([v[:,max(1,round(f*2048/R)):max(2,round(f*2048/R)+1,round(g*2048/R))].max(1) for f,g in zip(bands,bands[1:])])[::-1]
    palette=np.array([[13,16,30],[43,33,83],[100,69,167],[180,116,229],[255,183,138],[255,249,209]])
    Image.fromarray(np.stack([np.interp(m,[-88,-72,-55,-39,-24,-8],ch) for ch in palette.T],2).astype('uint8')).save(path)
def control(x,t,d):
    # Constrain the highest 10 ms RMS event, protecting intentional pre-roll.
    if t is None:return x
    center=.012 if t==0 else d-.014 if t==d else t+.011
    time=np.arange(len(x))/R
    env=energy(x)
    idx=abs(time-center)<.009
    ref=env[idx].max()
    if ref<env.max()*.05:raise ValueError(('weak sync',t,ref,env.max()))
    h=np.clip((abs(time-center)-.006)/.012,0,1)
    bound=ref*(1-.22*h)
    gain=np.minimum(1,bound/np.maximum(env,1e-8))
    gain=np.convolve(np.pad(gain,(110,110),mode='edge'),np.hanning(221)/110,'valid')
    return x*gain.reshape((-1,)+(1,)*(x.ndim-1))
def render(n,c,j):
    d,t,goal,k,label,p=spec[n]
    dest=OUT/n
    dest.mkdir(exist_ok=True)
    path=dest/(key(n,c,j)[len(n)+1:]+'.ogg')
    x,log=mix(n,c,j)
    if n=='scene_boss_defeat':x[:R*2]=control(x[:R*2],.3,2)
    if n!='core_hum':
        # Preserve audible onset and release without abrupt waveform edges.
        x=control(x,t,d)
        x=control(x,t,d)
    x*=10**((goal-loud(x))/20)
    for attempt in range(7):
        x=.79*np.tanh(x/.79)
        io(path,x)
        a=io(path)
        assert a.shape==x.shape and len(a)==frames(d)
        peak=tp(a)
        vol=loud(a)
        front,back=edge(a)
        hit=None if t is None else energy(a).argmax()/R
        if hit is not None and abs(hit-t)>.03:
            x=control(x,t,d)
            continue
        if peak>-1:
            x*=10**((-1.45-peak)/20)
            continue
        if abs(vol-goal)>.6 and attempt<4:
            x*=10**((goal-vol)/20)
            continue
        break
    meta=dict(file=path.relative_to(OUT).as_posix(),name=n,c=c,j=j,d=len(a)/R,hit=hit,tp=peak,lufs=vol,front=front,back=back,log=log,band=db(rms(fftfilter(a,200,500))),issues=[])
    issues=meta['issues']
    if front>5 and t!=d:issues.append('앞 무음')
    if back>30:issues.append('뒤 무음')
    if peak>-1:issues.append('피크')
    if t!=None and abs(hit-t)>.03:issues.append('동기')
    if n=='core_hum':
        meta.update(jump=abs(a[-1]-a[0]),diff=abs(db(rms(a[:8820])/rms(a[-8820:]))))
        if meta['diff']>3 or meta['jump']>np.percentile(abs(np.diff(a)),99):issues.append('경계')
    if a.ndim==2:
        meta.update(mono=db(rms(a.mean(1))/rms(a)))
        if meta['mono']< -3 or np.array_equal(a[:,0],a[:,1]):issues.append('채널')
        if n=='scene_boss_defeat':
            meta['knee']=energy(a[:R]).argmax()/R
            if abs(meta['knee']-.3)>.03:issues.append('앞다리')
    graph(path.with_suffix('.png'),a)
    path.with_suffix('.json').write_text(json.dumps(meta,ensure_ascii=False),encoding='utf8')
    print(path.parent.name,path.name,round(vol,1),round(peak,1),round(front,2),round(back,2),hit,issues,flush=True)
for n,(_,_,_,k,_,_) in spec.items():
    for c in range(1,4):
        if selected(n,c):
            for j in range(1,k+1):
                if not args.variant or j==args.variant:render(n,c,j)

def report():
    rows=[]
    for n in spec:
        for f in sorted((OUT/n).glob('c*.json')):
            rows.append(json.loads(f.read_text(encoding='utf8')))
    direction=['짐승','흑요석과 수정','공허']
    previews=[]
    for c in range(1,4):
        seq=['claw','claw','inhale','breath','wingbeat_ready','wingbeat','rush_ready','rush']
        paths=[OUT/('dragon_'+n)/(f'c{c}'+(f'_{i+1}' if i<2 else '')+'.ogg') for i,n in enumerate(seq)]
        if not all(f.exists() for f in paths):continue
        f=OUT/f'fight_c{c}.ogg'
        if not f.exists() or max(p.stat().st_mtime for p in paths)>f.stat().st_mtime:
            x=np.concatenate([io(p) for p in paths])
            io(f,x*.92)
            if tp(io(f))>-1:io(f,x*.75)
        a=io(f)
        previews.append(f'{f.name} · {len(a)/R:.2f} s · {tp(a):.2f} dBTP · {loud(a):.1f} LUFS')
    md=['# 흑요석 군주  |  효과음 후보','',f'{len(rows)}개 · MOSS-SoundEffect v2 Q8_0 (moss099-cuda, ACE 0.3.4) · 전 파일 공통',
        '','원본은 raw/의 48 kHz WAV. 채널 평균 후 44.1 kHz로 변환해 저역 정리, 200~500 Hz 보강, 에너지에 따라 구간 추출 및 길이 조정, 레벨 보정 후 Vorbis로 저장했다. 컷씬만 스테레오이며 바람·파편만 좌우에 펼쳤다. 모노 값은 합산 평균의 RMS 변화량이다.',
        '','10 ms 이동 RMS 최대점을 충격 시각으로 사용했다. 준비음은 최고점과 파일 끝을 함께 확인한다. 앞뒤 무음 기준은 −60 dBFS, 피크는 4배 보간 추정, LUFS는 K 가중 400 ms 게이트이며 400 ms 미만은 0으로 채웠다. 모두 저장한 OGG를 디코딩한 값이다. 루프는 500 ms 등전력 교차 후 경계 위치를 회전했다. Δ는 마지막과 첫 샘플의 절대 차이다.',
        '','비교용 후보이며 청취·게임 내 검증 전이다. 짐승 / 흑요석과 수정 / 공허 순이다.','',
        '## 싸움 미리듣기','',*previews,'','할퀴기 1 → 할퀴기 2 → 들숨 → 브레스 → 날갯짓 예고 → 날갯짓 → 돌진 예고 → 돌진. 같은 번호의 OGG를 순서대로 연결했다.',
        '','## 다시 만들기','','PowerShell에서 프로젝트 루트를 기준으로 실행한다. 실행 중인 MOSS와 NumPy, Pillow, libsndfile이 필요하다. 다른 설치 경로는 SNDFILE_DLL로 지정한다. --render는 저장한 원본으로 편집만 한다. --fresh는 해당 원본을 백업하고 새 시드로 다시 생성한다. 컷씬은 여러 원본을 공유하므로 --render로 조립한다.',
        '','~~~powershell','. "$HOME/.codex/skills/sfx-production/scripts/moss_env.ps1"','$env:ACE_EXE=$ace','& "$HOME/.cache/codex-runtimes/codex-primary-runtime/dependencies/python/python.exe" mod/tools/gen_ender_dragon_sfx.py dragon_step c1 --render','~~~','',
        '## 실측값','','|파일|초|최대점 s|dBTP|LUFS|앞 / 뒤 ms|200–500 Hz RMS dBFS|추가 검사|','|---|---:|---:|---:|---:|---:|---:|---|']
    for r in rows:
        hit='—' if r['hit'] is None else f"{r['hit']:.4f}"
        note=' '.join(r['issues'])
        if 'jump' in r:note+=f" Δ {r['jump']:.6f} · 200 ms {r['diff']:.2f} dB"
        if 'mono' in r:note+=f" 모노 {r['mono']:.2f} dB"
        if 'knee' in r:note+=f" 앞다리 {r['knee']:.4f} s"
        r['info']=note
        md.append(f"|[{r['file']}]({r['file']})|{r['d']:.3f}|{hit}|{r['tp']:.2f}|{r['lufs']:.2f}|{r['front']:.2f} / {r['back']:.2f}|{r['band']:.1f}|{note}|")
    md+=['','## 파일별 편집 기록','','원본 ID [추출 구간 초] → 배치 시각 +길이 ×상대 이득, 포락선 종류, 좌우 위치. hit는 타격, rise는 고조, jet·gust·bold는 분출 및 감쇠, body·wind는 지속, loop는 반복이다.']
    for r in rows:
        md+=['','### '+r['file'],'',*['- '+x for x in r.pop('log')]]
    md+=['','## 원본 생성 기록','','|ID|시드|요청 / 실측 초|프롬프트|','|---|---:|---:|---|']
    for n,c,id,p,s,seed in sources():
        wav=RAW/(id+'.wav')
        if not wav.exists():continue
        if wav.with_suffix('.json').exists():seed=json.loads(wav.with_suffix('.json').read_text())['seed']
        md.append(f'|[{id}](raw/{id}.wav)|{seed}|{s} / {len(io(wav))/48000:.3f}|{p}|')
    (OUT/'README.md').write_text('\n'.join(md),encoding='utf8')
    payload=json.dumps([rows,{n:v[4] for n,v in spec.items()},direction],ensure_ascii=False)
    (OUT/'index.html').write_text(page.replace('PAYLOAD',payload),encoding='utf8')
page="""<!doctype html><html lang="ko"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>흑요석 군주 · 효과음 비교</title>
<style>
*{box-sizing:border-box}body{background:#101019;color:#f4efff;max-width:1220px;margin:auto;padding:28px 4%;font:15px/1.6 'Malgun Gothic',sans-serif}h1{font-size:clamp(30px,5vw,58px);margin:12px 0;letter-spacing:-.06em}
header{background:radial-gradient(ellipse at top right,#472969,transparent 65%),#1a172a;border:1px solid #483354;border-radius:22px;padding:24px}small,p{color:#ccc1df}b{color:#dbb6ff}h2{font-size:21px;margin:28px 0 4px}p{margin:4px 0 16px}
.grid{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:14px}article{background:#1c1a29;padding:14px;border-radius:14px;border:1px solid #393449}article:has(:checked){border-color:#ce9dff;background:#302342}
button,select{background:#34284c;border:1px solid #685783;border-radius:9px;color:inherit;padding:8px 13px;cursor:pointer;font:inherit}button:hover,.playing{background:#c9a2ff;color:#160d23}img{display:block;width:100%;margin:10px 0;border-radius:6px}
nav{position:sticky;top:0;background:#101019f5;display:flex;align-items:center;gap:8px;flex-wrap:wrap;padding:12px 0;z-index:2}select{max-width:45%}label{cursor:pointer;display:block;font-weight:bold}input{accent-color:#e2b2ff}section{scroll-margin-top:112px}small{display:block;font-variant-numeric:tabular-nums}hr{border:none;border-top:1px solid #48415e;margin:16px 0}textarea{width:100%;height:200px}a{color:#dfbdff}
@media(max-width:740px){.grid{grid-template-columns:1fr}button,select{font-size:13px}nav{gap:4px}}
</style>
<header><b>END ISLE　 /　 BOSS SFX</b><h1>흑요석 군주</h1>
<p>c1 짐승은 숨과 근육, c2 흑요석과 수정은 갈리는 갑주, c3 공허는 안쪽으로 빨려 드는 공기를 강조합니다.</p>
<h2>싸움 미리듣기</h2><p>할퀴기 두 번 → 들숨 → 브레스 → 날갯짓 예고 → 날갯짓 → 돌진 예고 → 돌진</p><div class="grid" id="fight"></div></header>
<nav><select id="jump"><option value="">효과음 이동</option></select><button id="stop">■ 정지</button><button id="copy">선택 목록 복사</button><b id="status"></b></nav>
<textarea hidden id="fallback" readonly></textarea>
<small>변형은 한 세트로 선택합니다. 스펙트로그램은 왼쪽부터 시간, 아래부터 55 Hz~18 kHz입니다. 밝을수록 강합니다. <a href="README.md">제작 기록</a></small>
<main></main>
<script>
const [rows,labels,dirs]=PAYLOAD;
const $=s=>document.querySelector(s), player=new Audio(), storage='dragon-sfx-v1';
let choices={},active;
try{choices=JSON.parse(localStorage.getItem(storage)||'{}')}catch{}
function stop(){player.pause();if(active){active.classList.remove('playing');active.textContent=active.dataset.label;active=null}}
player.onended=stop;player.onerror=()=>{stop();$('#status').textContent='OGG 재생 오류'};
$('#stop').onclick=stop;
function play(path,label,loop=false){return '<button data-path="'+path+'" data-label="'+label+'" data-loop="'+loop+'">'+label+'</button>'}
function status(){$('#status').textContent=Object.keys(choices).length+' / '+Object.keys(labels).length+' 선택'}
status();
$('#fight').innerHTML=dirs.map((v,i)=>play('fight_c'+(i+1)+'.ogg','▶ c'+(i+1)+' '+v)).join('');
for(const [name,desc] of Object.entries(labels)){
 let list=rows.filter(r=>r.name===name);
 $('#jump').add(new Option(name,name));
 let cards=dirs.map((v,i)=>{
 let c=i+1, group=list.filter(r=>r.c===c);
 return '<article><label><input type="radio" name="'+name+'" value="'+c+'" '+(choices[name]==c?'checked':'')+'> c'+c+' · '+v+'</label><hr>'+group.map(r=>
 play(r.file,name==='core_hum'?'▶ 반복 재생':group.length>1?'▶ 변형 '+r.j:'▶ 재생',name==='core_hum')+
 '<img loading="lazy" alt="'+r.file+'" src="'+r.file.replace('.ogg','.png')+'"><small>'+r.d.toFixed(2)+'초 · '+r.tp.toFixed(2)+' dBTP · '+r.lufs.toFixed(1)+' LUFS<br>'+
 (r.hit===null?'':'최대점 '+(1000*r.hit).toFixed(1)+' ms · ')+'무음 '+r.front.toFixed(1)+' / '+r.back.toFixed(1)+' ms<br>'+r.info+'</small>').join('<hr>')+'</article>'}).join('');
 $('main').insertAdjacentHTML('beforeend','<section id="'+name+'"><h2>'+name+'</h2><p>'+desc+'</p><div class="grid">'+cards+'</div></section>')
}
document.onclick=e=>{let b=e.target;if(!b.dataset.path)return;let same=b===active;stop();if(same)return;active=b;b.classList.add('playing');b.textContent='■ 정지';player.src=b.dataset.path;player.loop=b.dataset.loop==='true';player.play().catch(()=>{if(active===b)stop()})};
document.onchange=e=>{let a=e.target;if(a.id==='jump'){if(a.value)document.getElementById(a.value).scrollIntoView();return}if(a.type==='radio'){choices[a.name]=a.value;status();try{localStorage.setItem(storage,JSON.stringify(choices))}catch{}}};
$('#copy').onclick=async()=>{let text=Object.keys(labels).filter(n=>choices[n]).map(n=>n+' = c'+choices[n]).join('\\n');
if(!text){$('#status').textContent='후보를 먼저 고르세요';return}
let f=$('#fallback');try{await navigator.clipboard.writeText(text)}catch{f.hidden=false;f.value=text;f.select();if(!document.execCommand('copy')){$('#status').textContent='Ctrl+C로 복사';return}f.hidden=true}
$('#status').textContent='복사 완료'};
</script></html>"""
report()
