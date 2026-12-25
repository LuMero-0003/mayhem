"""Siege Giant SFX. Python 3.13 / numpy scipy soundfile Pillow ffmpeg."""
from pathlib import Path
import argparse,subprocess as sp,json,re,csv
import numpy as np,scipy.signal as sig,soundfile as sf
from PIL import Image,ImageDraw
from functools import lru_cache
ROOT=Path(__file__).resolve().parents[1]
out=ROOT/('build' if (ROOT/'build/sfx_candidates/siege_giant/source').exists() else '')/'sfx_candidates/siege_giant'
src=out/'source'
R=44100
pi=2*np.pi
names=['giant_fist','giant_crash','giant_boulder','scene_shift_2']
lengths=[.8,1.6,1.5,4.]
# Layer offsets in seconds and linear gains, global or per candidate.
layers={'attack':(0,1),'mass':(0,1),'material':(0,1),'debris':(0,1),'recoil':(0,1),'roar':(0,1),'shield':(0,1),'burst':(0,1)}
overrides={} # e.g. {('giant_crash',2,'recoil'):(.03,.85)}
labels=['돌주먹','공성추 충돌','낙석','2페이즈 전환']
titles=[['석회암 판','모서리 파쇄','자갈 압착','철테 건틀릿'],['참나무 파열','쇠테 반동','기둥 전단','공성추 비틀림'],['지반 함몰','화강암 분리','파편 비','바위 구름'],['성탑 붕괴','휘는 쇠창살','석벽 마찰','핵의 압력']]
desc=[['넓은 돌판이 흙을 누른 뒤 가루가 짧게 흩어진다.','각진 돌의 단단한 타격 뒤 작은 조각이 튄다.','둔한 주먹 아래 자갈이 밀려나며 부서진다.','낮은 통울림 뒤 쇠테가 짧게 떨린다.'],['두꺼운 나무가 세로로 갈라지고 쐐기가 떨어진다.','돌에 걸린 쇠테와 사슬이 뒤로 튕긴다.','기둥의 깊은 균열이 아래로 번지며 돌이 쏟아진다.','나무가 비틀리고 무게를 잃은 공성추가 땅을 긁는다.'],['흙이 내려앉고 무거운 바위 가루가 퍼진다.','단단한 바위가 두 덩어리로 쪼개져 멀리 구른다.','밝은 돌 조각이 넓고 길게 쏟아진다.','파열 뒤 큰 덩어리들이 불규칙하게 굴러 멎는다.'],['큰 돌이 좌우로 무너지고 석문이 낮게 운다.','쇠창살이 옆으로 휘고 금속 마찰이 길게 이어진다.','벽 두 채가 밀리듯 돌 마찰과 먼지가 차오른다.','사슬이 끊어진 뒤 얇은 유리 균열이 넓어진다.']]
chosen={0:4,1:3,2:1,3:1}
counts={0:3,4:4,9:3}
scenes={3,16,17,18,19,20}
events={4:0,6:0,7:.9,9:0,10:.8,11:0,12:0,13:0,15:0,17:.8,18:0,19:2.2}
catalog=[
('giant_step','발걸음',.5,-29,'석회암 발판|마른 돌길|철테 하중|흙먼지','흙에 내려앉는 낮은 돌기둥|작은 돌이 발 옆으로 튀는 짧은 걸음|둔한 발소리 뒤 가볍게 흔들리는 쇠테|발밑 자갈이 눌리고 먼지가 밀리는 걸음'),
('giant_swing','돌주먹 준비',.45,-24,'돌 관절|쇠사슬|공성추 바람|마찰 가속','관절의 짧은 마찰에서 묵직한 바람으로|쇠고리가 당겨진 뒤 빠르게 휘두름|나무의 뒤틀림과 넓은 저음 바람|거친 돌 긁힘을 밀고 나오는 빠른 바람'),
('giant_slam','양팔 내려찍기',1.4,-17.4,'균열선|쌍격|철테 진동|지반 붕괴','첫 충격에서 돌 균열이 퍼짐|양팔이 근소한 시차로 떨어지고 땅이 울림|충격 뒤 쇠테와 나무가 함께 떨림|지면이 내려앉고 자갈이 길게 밀려남'),
('giant_charge','돌진 예고',.9,-21,'장력|사슬 걸림|통나무 압력|성문 잠금','발구름에서 조여 오는 돌 마찰로 연결|사슬 고리가 연속으로 걸린 뒤 출발|쇠테와 참나무가 함께 휘어짐|성문이 잠기며 낮은 포효가 커짐'),
('giant_charge_run','돌진 질주',.9,-20.7,'돌발굽|바퀴 자국|사슬 질주|지면 분쇄','세 번의 돌 발굽과 밀려나는 바람|구르는 바위와 좌우로 긁히는 마찰|두꺼운 사슬이 부딪히며 가속|잘게 부서지는 지면과 거센 돌풍'),
('giant_upheaval','지면 솟구침',.7,-29,'흙 갈림|돌날|지층 균열|자갈 분출','짧게 찢어지는 흙과 돌가루|얇은 바윗날이 솟고 모서리가 떨어짐|낮은 균열의 뒤를 잔돌이 따름|마른 자갈이 위로 튀고 가라앉음'),
('giant_throw','바위 던지기',1,-21,'흙뿌리|쇠 관절|바위 비틀기|강풍','흙을 뽑아 올린 뒤 짧게 던짐|사슬이 당겨지며 관절이 힘을 받음|돌을 비틀어 뜯고 거칠게 놓음|통나무가 휘고 큰 바람이 스침'),
('giant_armor','바위 갑옷 부착',.6,-23,'석판 밀착|쇠고리 체결|옥빛 흡착|자갈 결집','낮은 맞물림 뒤 얇은 유리 울림|철제 걸쇠가 잠기며 핵이 울림|유리질 결이 안으로 모임|돌조각이 달라붙고 핵이 짧게 뜀'),
('giant_armor_break','바위 갑옷 파괴',.7,-21.5,'모서리 균열|유리 박리|석판 분할|철테 이탈','단단한 돌이 깨지고 칩이 튐|핵 표면의 밝은 유리 균열|갑옷 판이 두 조각으로 갈라짐|돌이 부서지고 고리가 튀어나옴'),
('giant_wall_break','벽 파괴',.6,-20.5,'목재 파쇄|석벽 붕괴|보강재 절단|블록 와해','두꺼운 나무가 길게 쪼개짐|석회암이 깨지며 흙먼지가 내려앉음|나무와 돌 사이가 뜯어짐|작은 블록이 연달아 무너짐'),
('boss_core_hum','핵의 맥박',4,-31,'옥빛 숨결|유리 결|깊은 동공|거친 핵','낮은 숨결과 얇은 유리 맥동|유리 알갱이가 박동에 따라 번짐|속이 빈 돌의 공명이 낮게 부풀어 오름|불안정한 마찰 사이로 핵이 맥동'),
('raid_telegraph','바닥 예고',.4,-28,'돌 긁힘|균열 신호|돌판 이동|먼지 마찰','낮게 한 번 긁는 마른 돌|작은 금이 생기고 날카롭게 사라짐|두꺼운 판이 어긋나며 나는 마찰|둔한 압력과 짧은 흙먼지'),
('scene_intro','등장',5.5,0,'바람의 협곡|멀리서 울리는 쇠|잠든 성벽|핵의 징후','협곡의 횡풍에서 거대한 석문 앞으로|흔들리는 쇠사슬에 이어 팽팽한 장력|석벽의 낮은 마찰과 바람의 대비|조용한 먼지 뒤 잠든 핵의 약한 박동'),
('scene_unseal','봉인 해제',3.7,0,'석문 기립|끊어진 사슬|깨어난 성벽|옥빛 압력','사슬 파열 후 석문이 크게 회전|쇠고리가 튀고 길게 뒤틀리는 포효|바닥을 밀어 올리는 돌 마찰|쇠와 유리의 마찰이 포효로 변함'),
('scene_shift_3','3페이즈 전환',4,0,'성문 파열|창살 절단|핵 노출|폭주 균열','철문이 통째로 떨어지고 핵이 격하게 떨림|양쪽 창살이 찢어지는 금속 마찰|유리질 파편이 포효 위로 번짐|쇠사슬과 균열이 겹쳐 보호막이 터짐'),
('scene_boss_defeat','거인 붕괴 · 승리',5.5,0,'성탑 낙하|철문 좌굴|석조 붕괴|꺼지는 핵','무릎 충격 뒤 성탑이 아래로 무너짐|휘어지는 철문과 잔해의 반동|갈라진 벽돌과 흙먼지가 넓게 퍼짐|떨어지는 돌 사이로 핵의 빛이 사라짐'),
('scene_boss_win','거인 포효 · 패배',5,0,'공성추 거상|강철의 탄식|석문 울림|핵의 숨결','나무를 치켜들며 돌과 쇠가 함께 울림|쇠창살이 비틀리며 긴 마찰음이 남음|저음의 거대한 석문이 열리듯 포효|불안정한 유리질 마찰과 굵은 숨소리')]
for n,l,d,vol,t,b in catalog:
 names.append(n);labels.append(l);lengths.append(d);titles.append(t.split('|'));desc.append(b.split('|'))


def time(d):return np.arange(round(d*R))/R
def filt(x,a,b):return sig.sosfilt(sig.butter(3,[a,b],fs=R,btype='bandpass',output='sos'),x,axis=0)
def peak(x):return x/(np.max(np.abs(x))+1e-12)
def rms(x):return np.sqrt(np.mean(x*x)+1e-16)
def db(x):return 20*np.log10(rms(x))
def roll(t,attack,release):return np.minimum(1,t/attack)*np.minimum(1,(len(t)/R-t)/release)
@lru_cache(None)
def raw(i,j=1):
 x,r=sf.read(src/f'{i:02}_{j}.wav',always_2d=True)
 return sig.resample_poly(x.mean(1),R,r)
def render(idx,c,j=1):
 gen=np.random.default_rng(605000+idx*1000+c*40+j)
 duration=lengths[idx]
 n=round(R*duration)
 stereo=idx in scenes
 y=np.zeros((n,2))
 def put(layer,at,x,g,p=0):
  delay,vol=overrides.get((names[idx],c,layer),layers[layer])
  start=round((at+delay)*R)
  if start>=n:return
  z=x[:n-start,None]*(g*vol)*np.sqrt([1-p,1+p])
  y[start:start+len(z)]+=z
 def noise(t,a,b):return filt(gen.normal(size=len(t)),a,b)
 def sample(i,d,lo,hi,rate=1,ver=1,offset=None):
  x=raw(i,ver)
  if offset is None:offset=max(0,abs(x).argmax()/R-.004)
  t=time(d)
  z=np.interp((offset+t*rate)*R,np.arange(len(x)),x,right=0)
  return peak(filt(z,lo,hi)*roll(t,.0008,.025))
 def dust(at,d,g,pan=0):
  t=time(d)
  put('debris',at,peak(noise(t,175,2400)*roll(t,.04,d*.48)*np.exp(-2*t/d)),g,pan)
 def chips(at,d,count,g,scale=1):
  for l in range(count):
   u=gen.uniform(0,1)**1.65
   t=time(gen.uniform(.038,.16)*scale)
   f=gen.uniform(425,2800)/scale
   z=noise(t,380,9000)+.77*np.sin(pi*f*t)+.31*np.sin(pi*1.64*f*t)
   z*=np.exp(-t*gen.uniform(41,167)/scale)*roll(t,.00042,.02)
   put('debris',at+d*u,peak(z)*gen.uniform(.36,1)*(1-u)**.8,g,gen.uniform(-.9,.9))
 def thump(at,f,d,g):
  t=time(d)
  z=sum(np.sin(pi*(f*m*t+q*(1-np.exp(-58*t))))*a for m,q,a in [(1,1.1,1),(1.55,.74,.42),(3.83,.45,.26),(5.24,.21,.21)])
  z+=peak(noise(t,145,490))*.65
  put('mass',at,peak(z*np.exp(-t*4.8/d)*roll(t,.002,.027)),g)
 def snap(at,g,lo=280,hi=6900,p=0):
  t=time(.125)
  z=noise(t,lo,hi)*np.exp(-65*t)+noise(t,180,760)*np.exp(-33*t)*2.4
  put('attack',at,peak(z*roll(t,.0007,.013)),g,p)
 def fracture(at,d,g,p=0):
  for u in sorted(gen.uniform(0,1,10)):
   t=time(.097)
   z=noise(t,540,7600)+np.sin(pi*t*gen.uniform(220,580))
   put('material',at+u*d,peak(z*roll(t,.00051,.016)*np.exp(-t*86)),g*(1-u*.62),p)
 if idx>=4:
  t=time(duration)
  k=c-1
  def pick(*vals):return vals[k]
  def bed(i,at,d,g,lo=150,hi=5400,rate=1,off=None,p=0,attack=.008,fall=.07,layer='material',reverse=False):
   z=sample(i,d,lo,hi,rate,1,off)
   if reverse:z=z[::-1]
   u=time(d)
   z*=roll(u,attack,fall)
   put(layer,at,peak(z),g,p)
  def air(at,d,g,low,high,p=0,up=.35,layer='material'):
   u=time(d)
   z=noise(u,low,high)*roll(u,d*up,d*(1-up))
   put(layer,at,peak(z),g,p)
  def jade(at,d,g,p=0):
   u=time(d)
   z=noise(u,370,640)+.47*noise(u,1020,1260)+.19*noise(u,2740,3390)
   put('shield',at,peak(z*roll(u,.009,d*.73)*np.exp(-u*2/d)),g,p)
   bed(27,at,d,g*.53,1010,6450,.79,.23+k*.44,p,.018,d*.74,'shield')
  def groan(at,d,g,hard=False):
   u=time(d)
   for side in [-1,1]:
    z=sample(pick(15,14,21,17),d,180,2800,.71+.055*side,1,.13+.06*side)
    q=sample(25 if hard else pick(14,25,15,16),d,199,4100,.84-.08*side,1,.18)
    rough=noise(u,175,403)
    env=roll(u,.18,d*.28)*(.8+.18*np.sin(u*5.7)+.12*np.sin(u*14.1))
    z=peak(z)+(.96 if hard else .53)*peak(q)+peak(rough)*(1+.91*np.sin(pi*(29*u+1.3*np.sin(8*u)+.41*np.sin(17*u))))
    put('roar',at,peak(z*env),g,side*.57)
  if idx==4:
   thump(.001,pick(61,78,67,58)*gen.uniform(.93,1.07),pick(.31,.21,.27,.36),.91)
   snap(.001,.26,143,2100)
   bed(pick(4,3,1,9),0,.32,.38,100,3100,gen.uniform(.71,.9),None,0,.001,.17)
   chips(.031,.36,pick(5,16,7,11),.074,gen.uniform(.78,1.51))
   if c==3:bed(19,.052,.29,.099,670,6300,1,.22+j*.034)
   if c==4:bed(21,.026,.423,.155,165,2350,.9,1.23+j*.17)
   dust(.028,.472,.068)
   bed(pick(1,3,19,21),.015,.291,gen.uniform(.083,.151),260,3600,gen.uniform(.75,1.16),(.137+j*.031 if c!=4 else 1.2+j*.1),0,.004,.128)
  if idx==5:
   bed(pick(21,19,20,15),0,.33,.34,128,5100,.95,pick(1.08,.17,.7,.81),0,.002,.145)
   bed(22,.065,.385,.47,86,2400,1.48,3.39,0,.24,.044)
   air(.028,.422,pick(.23,.27,.44,.35),100,pick(1010,1690,720,2800),up=pick(.68,.74,.55,.84))
   if c==2:bed(28,.16,.16,.18,700,5500)
  if idx==6:
   thump(.001,pick(53,61,55,45),.77,1.08)
   snap(.001,.64,183,4600)
   bed(pick(7,9,8,13),0,.92,.66,86,5200,.77,None,0,.001,.37)
   fracture(.014,.235,.235)
   chips(.037,1.24,pick(40,27,23,69),.117,1.48)
   air(.05,1.32,.17,42,191,up=.11)
   if c==2:thump(.077,74,.49,.47);snap(.081,.37)
   if c==3:bed(19,.046,.95,.22,710,7200,.86,.13);bed(20,.09,.81,.25,116,1160,.81,.61)
   if c==4:bed(21,.11,1.26,.23,137,2700,.89,1.61)
  if idx==7:
   thump(.001,66,.29,.51)
   bed(pick(15,19,20,14),.001,.87,.32,133,4600,1,.4,0,.009,.06)
   bed(19,.13,.74,.18,510,5900,1.13,.119,0,.34,.06)
   groan(.12,.77,.39)
   air(.29,.61,.41,104,650,up=.92)
   snap(.876,1.09,174,3950)
   thump(.874,78,.091,.7)
  if idx==8:
   pattern=pick([0,.172,.341],[0,.134,.265,.378],[0,.193,.307,.407],[0,.104,.191,.33,.418])
   for u in pattern:
    thump(u,gen.uniform(62,99),.19,.49)
    bed(pick(3,29,19,21),u,.206,.27,160,5500,gen.uniform(.88,1.24),gen.uniform(.11,.57),0,.003,.13)
    snap(u,.25,210,2800)
   air(0,.886,.29,114,1540,up=.38)
   bed(22,.003,.86,.29,65,920,.91,3.086,0,.235,.39,reverse=True)
   dust(.36,.54,.063)
  if idx==9:
   # Broad rising grit instead of ten identical sharp transients.
   thump(.001,gen.uniform(118,159),.076,.066)
   u=time(.193)
   z=noise(u,245,pick(1150,2660,934,3400))*roll(u,.013,.17)
   put('attack',.001,peak(z),.31)
   bed(pick(21,24,15,13),.002,.49,.29,213,4900,gen.uniform(.63,1.17),gen.uniform(.138,.65),0,.018,.219)
   chips(.019,.54,pick(19,13,23,55),.104,gen.uniform(.61,1.15))
   air(.008,.574,.29,229,pick(778,1950,1040,2400),up=.21)
   if c==2:fracture(.024,.152,.113)
   if c==3:bed(7,.029,.45,.183,210,1400,.74,.17*j)
   dust(.08,.62,.063)
  if idx==10:
   bed(24,0,.295,.36,128,5000,.83,None,0,.001,.13)
   bed(pick(21,19,15,20),.088,.586,.26,114,3500,.87,.43+k*.178)
   groan(.165,.586,.27)
   air(.51,.434,.24,155,1270,up=.73)
   bed(22,.68,.32,.37,108,2500,1.42,3.44,0,.123,.115)
   u=time(.187)
   z=noise(u,116,1800)*np.exp(-u*24)*roll(u,.007,.058)
   put('attack',.794,peak(z),.99)
   thump(.797,87,.17,.59)
  if idx in [11,12,13,15]:
   g={11:.7,12:.46,13:.74,15:.51}[idx]
   thump(.001,gen.uniform(83,111),.16,g if idx!=15 else .15)
   snap(.001,.14 if idx==15 else .59,210,2460 if idx==15 else 5980)
   if idx==11:
    bed(pick(4,19,27,3),0,.269,.41,163,4900,.84,None,0,.001,.11)
    jade(.026,.549,pick(.11,.14,.34,.093))
    if c==2:bed(19,.067,.32,.33,482,7200,1.25,.15)
    if c==3:air(.001,.258,.22,410,1040,up=.57)
    if c==1:bed(7,.015,.24,.25,110,1160,1.18)
    if c==4:chips(.019,.257,17,.122,.84)
   if idx==12:
    bed(pick(2,18,7,28),0,.39,.55,430,9600,1.24,None,0,.001,.17)
    chips(.007,.64,pick(23,44,18,15),.171,.71)
    fracture(.008,pick(.095,.184,.23,.13),.27)
    if c==2:jade(.038,.3,.19)
   if idx==13:
    bed(pick(30,13,8,21),0,.54,.63,145,7100,1.18,None,0,.001,.22)
    bed(pick(4,30,3,30),.044,.43,.26,235,4400,1.09)
    chips(.024,.496,pick(12,32,18,42),.165,1.15)
    fracture(.007,.256,.181)
   if idx==15:
    bed(pick(15,24,21,23),0,.36,.46,177,pick(1280,2510,1750,890),.84,None,0,.001,.24)
    air(.003,.341,.35,197,pick(920,1470,685,1800),up=.03)
    if c in [1,3]:bed(21,.026,.29,.33,338,2310,.78,.78+c*.21,0,.007,.14)
    if c==2:fracture(.022,.103,.171)
   dust(.041,duration-.041,.041)
  if idx==14:
   # Circular synthesis. Each pulse wraps its own tail around the playback boundary.
   q=gen.normal(size=n)
   hz=np.fft.rfftfreq(n,1/R)
   def band(f,w):
    return peak(np.fft.irfft(np.fft.rfft(q)*np.exp(-((hz-f)/w)**2),n=n))
   hum=band(pick(77,94,63,83),6)*.44+band(pick(236,327,216,308),24)*.22
   hum+=band(1540,210)*pick(.024,.061,.017,.044)
   for m in range(8):
    u=time(.91)
    v=peak(noise(u,284,399))*pick(.12,.27,.08,.21)+peak(noise(u,866,1150))*.066
    v+=np.sin(pi*(pick(78,96,67,84)*u+.41*(1-np.exp(-19*u))))*.67
    v*=roll(u,.033,.37)*np.exp(-u*pick(7,9,5,8))
    hum[(np.arange(len(v))+round(m*R/2))%n]+=v*(1+.095*np.cos(m*np.pi/2))
   return np.roll(hum,-round(pick(0,.05,.025,0)*R))
  if not stereo:
   y[:,0]+=noise(t,326,2930)*(.006 if idx==4 else .0038)
   z=filt(y[:,0],88 if idx==9 else 35,14900)*roll(t,.00029,.009)
   if idx==9:
    z*=np.interp(t,[0,.018,.032,.092,.31],[1.48,1.53,.71,.71,1])
   if idx in events:
    delta=abs(t-events[idx])
    z*=np.interp(delta,[0,.018,.035,.10,.38],[1.17,1.17,.69,.76,.91])
   return z

  # Camera-relative stereo cues
  for side in [-1,1]:
   bed(23,0,min(3.9,duration),.045,177,1830,.72,.12+side*.09,side*.73,.001,.46)
   if idx==16:
    air(.001,5.48,pick(.24,.13,.14,.12),165,1160,side*.86,.39)
    bed(19,0,2.55,pick(.106,.19,.09,.08),643,6000,.84,.4+side*.19,side*.58,.004,.57)
    bed(pick(15,25,21,17),2.6,2.18,.29,142,2440,.84,.3+side*.19,side*.48,.028,1.12)
    bed(19,2.605,1.18,.18,460,5100,1,.3+side*.17,side*.56)
   if idx==17:
    bed(19,0,.8,.27,412,6600,.89,.37+side*.2,side*.61,.002,.046)
    bed(pick(28,25,19,14),.8,.7,.42,262,7900,1+side*.056,None,side*.84,.001,.36)
    bed(pick(21,15,13,20),.9,.7,.32,172,4500,1,.19+.14*side,side*.54,.043,.25)
   if idx==18:
    bed(pick(25,25,16,14),0,1.28,.43,184,6600,1+side*.097,.62+side*.28,side*.74,.002,.39)
    bed(pick(26,19,27,28),.081,1.05,.29,284,6900,.84,None,side*.48)
    bed(27,2.78,1.22,.13,580,7220,1.11,.56+side*.26,side*.91,.046,.076)
   if idx==19:
    bed(pick(20,25,15,17),.5,1.57,.26,160,2760,.74,.22+side*.13,side*.52,.07,.35)
    bed(pick(26,7,13,9),2.2,1.92,.43,157,4800,.82+side*.066,.013+side*.01,side*.81,.001,1.25)
    bed(21,2.37,3.13,.14,218,4360,.77,.13+side*.12,side*.77,.13,2)
   if idx==20:
    bed(pick(15,21,20,23),0,.693,.26,142,2100,.94,.43+side*.18,side*.44,.002,.21)
    bed(pick(20,25,14,27),.7,2.46,.21,178,2810,.89,.24+side*.14,side*.67,.12,.92)
    bed(15,3.38,1.62,.17,210,2400,.87,.64+side*.43,side*.57,.23,1.35)
  if idx==16:
   air(2.6,1.35,.33,110,304,up=.12)
   jade(4,1.19,pick(.13,.11,.155,.23))
  if idx==17:
   snap(.8,1.32,510,8700);thump(.8,70,.29,.77)
   fracture(.815,.137,.34)
   groan(1.7,1.3,.44)
   dust(2.82,.88,.13)
  if idx==18:
   thump(0,54,.33,1.09);snap(0,.87)
   chips(.005,1.18,99,.152,.96)
   groan(.3,2.5,.39,True)
   jade(2.8,1.18,pick(.13,.11,.24,.18))
   chips(3.81,.175,23,.065,.72)
   snap(3.973,.84,530,9400)
  if idx==19:
   thump(.3,62,.26,.79);snap(.3,.45)
   thump(2.2,49,.47,1.32);snap(2.2,.95)
   chips(2.203,3.21,pick(103,62,149,84),.17,1.33)
   jade(2.5,2,pick(.128,.113,.117,.23))
   dust(4.18,1.32,.071)
  if idx==20:
   air(0,.67,.28,176,684)
   groan(.7,2.9,.48,True)
   dust(3.3,1.69,.116)
  air(duration-.45,.45,.019,236,1560)
  if idx!=18:air(duration-.15,.15,.024,310,2090,up=.71)
  return filt(y,37,15500)*roll(t,.00036,.005 if idx==18 else .014)[:,None]


 if not stereo:
  i=idx*4+c
  f=[[74,91,69,82],[61,73,55,63],[49,58,65,51]][idx][c-1]*gen.uniform(.96,1.04)
  d=[[.28,.21,.35,.26],[.44,.35,.6,.52],[.64,.54,.48,.73]][idx][c-1]
  thump(.001,f,d,1.04 if idx==2 else .86)
  snap(.001,[.42,.62,.32,.54][c-1],190,4900)
  z=sample(i,duration,107,11000,[.88,.97,.79,.84][c-1]*gen.uniform(.94,1.035),j)
  t=time(duration)
  put('material',0,z*(.35+.65*np.exp(-13*t))*(np.exp(-11*t) if idx==0 and c==4 else 1),.87)
  if idx==0:
   chips(.022,[.47,.61,.55,.36][c-1],[13,19,36,9][c-1],.127,gen.uniform(.72,1.39))
   if c==1:dust(.031,.73,.146)
   if c==2:fracture(.008,.104,.143)
   if c==3:
    dust(.032,.71,.185)
    put('material',.054,sample(3,.62,240,5200,.84,j,.19),.19)
   if c==4:put('recoil',.068,sample(16,.49,980,9200,1.35,offset=.29),.12)
   dust(.18,.62,.028)
  if idx==1:
   fracture(.009,[.22,.12,.37,.29][c-1],.34)
   chips(.045,1.39,[25,28,54,19][c-1],.135,1.3)
   dust(.21,1.39,.09)
   if c==1:
    put('material',.052,sample(8,1.43,159,7200,.82),.36)
    fracture(.17,.34,.19)
   if c==2:
    put('recoil',.125,sample(16,1.31,520,9700,1.14,offset=.19),.29)
    thump(.39,89,.27,.247)
   if c==3:
    put('debris',.15,sample(13,1.41,130,5900,.87),.34)
    thump(.285,63,.52,.252)
   if c==4:
    put('recoil',.18,sample(15,1.26,140,2600,.78,offset=.25),.23)
    thump(.54,74,.37,.25)
    fracture(.42,.31,.135)
  if idx==2:
   dust(.04,1.46,[.196,.102,.151,.124][c-1])
   chips(.035,1.39,[38,22,91,36][c-1],.164,[1.28,1.8,.74,1.48][c-1])
   fracture(.012,.21,.236)
   if c==1:put('material',.015,sample(13,1.24,83,1760,.69),.37)
   if c==2:
    thump(.166,91,.315,.36)
    snap(.173,.27)
    thump(.532,122,.24,.157)
   if c==3:put('debris',.046,sample(13,1.34,650,8900,1.23),.39)
   if c==4:
    for a in [.109,.238,.47,.79,1.04]:
     thump(a,gen.uniform(68,138),.26,.33*(1-a*.8))
     snap(a,.25*(1-a*.8),160,3700)
  t=time(duration)
  if idx==0 and c==4:fracture(.04,.094,.13)
  if idx==1:
   for off in [.01,.051,.092]:
    u=time(.22)
    z=sum(np.sin(pi*u*f0)*np.exp(-u*dec) for f0,dec in [(234,35),(612,51),(1093,71)])
    put('material',off,z*roll(u,.0014,.03),gen.uniform(.053,.095))
  q=t[-1]-t
  y[:,0]+=noise(t,420,4250)*(.26+.74*np.exp(-t*7))*.008
  z=filt(y[:,0],32,15500)*roll(t,.00064,.012)
  if idx==2:z*=np.interp(t,[0,.018,.04,.11,.22],[1.18,1.18,.65,.72,1])
  return z

 # Cutscene. Dedicated stereo beds, independent of the in-game stinger.
 thump(0,55,.37,.77)
 snap(0,.88)
 fracture(.007,.165,.27)
 chips(0,1.2,[88,39,69,57][c-1],.151,1.38)
 for sign in [-1,1]:
  z=sample([13,6,7,13][c-1],1.19,167,6900,1+sign*.114,offset=.018 if sign==1 else .174)
  put('material',.018 if sign==1 else .078,z*roll(time(1.19),.016,.27),.33,sign*.69)
  if c in (2,4):
   put('debris',.082,sample(16,1.02,470,7150,1.12+sign*.17,offset=.09),.205,sign*.77)
  t=time(2.5)
  env=roll(t,.19,.46)*(.75+.22*np.sin(4.2*t+sign*.64)+.09*np.sin(13*t))
  z=sample([15,14,15,17][c-1],2.5,185,3700,[.78,.91,.63,.85][c-1]+sign*.055,offset=.16+.115*sign)
  q=sample([14,17,13,16][c-1],2.5,220,2600,.77+sign*.049,offset=.18)
  z=peak(z+.62*q)
  rub=noise(t,194,510)+.34*noise(t,630,1550)
  rasp=np.tanh(2.5*rub)*(1+.45*np.sin(pi*(27*t+1.97*np.sin(7*t))))
  roar=filt(z+.13*rasp,175,3450)*env
  grain=noise(t,189,391)
  phase=pi*(gen.uniform(24,45)*t+1.4*np.sin(5.13*t)+.48*np.sin(14.47*t))
  roar+=peak(grain)*(.29+.68*np.maximum(0,np.sin(phase))**3)*env*1.89
  put('roar',.30,peak(roar),.31,sign*.61)
  t=time(1.2)
  ring=noise(t,1370,3010)*.093+noise(t,4210,6820)*.021
  glass=sample(18,1.2,900,8300,1.07+sign*.11,offset=.13+.45*(c-1))
  put('shield',2.8,peak((ring+glass*[.81,.49,.66,1.1][c-1])*roll(t,.07,.057))*(.23+.65*t**3)*(.88+.12*np.sin(7*c*t)),.088 if c!=4 else .104,sign*.86)
 t=time(.028)
 z=noise(t,520,9000)+noise(t,240,2600)*1.43
 chips(3.815,.166,19,.046,.63)
 put('burst',3.972,peak(z*roll(t,.003,.016)),.63)
 put('burst',3.971,sample(18,.029,590,10900,1.11),.33,-.36)
 return filt(y,35,15700)*roll(time(4),.00037,.006)[:,None]
def levels(x):
 ch=1 if x.ndim==1 else 2
 cmd=['ffmpeg','-hide_banner','-nostats','-f','f32le','-ar',str(R),'-ac',str(ch),'-i','pipe:0','-af','ebur128=peak=true','-f','null','-']
 r=sp.run(cmd,input=x.astype('<f4').tobytes(),capture_output=True,check=True)
 s=r.stderr.decode(errors='ignore').split('Summary:')[-1]
 return [float(re.search(k+r'\s+([-0-9.]+)',s)[1]) for k in ['I:','Peak:']]
def encode(p,x):
 ch=1 if x.ndim==1 else 2
 sp.run(['ffmpeg','-v','error','-y','-f','f32le','-ar',str(R),'-ac',str(ch),'-i','pipe:0','-fflags','+bitexact','-c:a','libvorbis','-q:a','6',str(p)],input=x.astype('<f4').tobytes(),check=True)
 y,r=sf.read(p)
 assert y.shape==x.shape and r==R
 return y
def stats(p,y):
 l,pk=levels(y)
 a=y[:,None] if y.ndim==1 else y
 m=abs(a).max(axis=1)
 active=np.flatnonzero(m>.001)
 power=np.sum(np.abs(np.fft.rfft(a,axis=0))**2,axis=1)
 f=np.fft.rfftfreq(len(y),1/R)
 bands=[round(float(10*np.log10(power[(f>=a)&(f<b)].sum()/power.sum()+1e-14)),1) for a,b in [(40,120),(200,500),(1000,5000)]]
 v=[p.relative_to(out).as_posix(),len(y)/R,len(y),a.shape[1],round(np.argmax(m)*1000/R,2),pk,l,round(active[0]*1000/R,2),round((len(y)-1-active[-1])*1000/R,2),*bands]
 return v
def plot(p,y):
 a=y if y.ndim==1 else y.mean(1)
 f,t,z=sig.spectrogram(a,R,nperseg=1024,noverlap=944)
 sel=np.round(np.geomspace(52,14000,180)/f[1]).astype(int)
 a1=np.clip((10*np.log10(z[sel[::-1]]+1e-14)+106)/76,0,1)
 rgb=np.array([[7,15,26],[18,44,71],[27,113,141],[86,227,206],[255,214,133],[255,249,229]])
 img=Image.fromarray(np.stack([np.interp(a1,np.linspace(0,1,6),v) for v in rgb.T],axis=-1).astype('uint8')).resize((800,172))
 pic=Image.new('RGB',(800,240),'#080f19');pic.paste(img,(0,68))
 draw=ImageDraw.Draw(pic)
 for i,u in enumerate(np.array_split(a,800)):
  draw.line((i,34-max(u)*37,i,34-min(u)*37),fill='#66ebd4')
 if len(a)==4*R and y.ndim==2:
  for u in [.3,1.2,2.8,3.975]:
   for b in range(68,240,8):draw.line((u*200,b,u*200,b+3),fill='#ffcb78')
 pic.save(p.with_suffix('.png'))
@lru_cache(None)
def track(key):
 z,r=sf.read(src/(key+'.ogg'));assert r==R
 return z
def music_for(i):
 n=round(lengths[i]*R)
 if i in [3,18]:
  m=np.zeros((n,2));x=track('shift_12' if i==3 else 'shift_23')
  m[R//4:R//4+len(x)]=x*.66
  return m
 if i==17:
  a=time(3.7)[:,None]
  u=np.minimum(1,a/3)*np.pi/2
  return .9*(track('seal')[-n:]*np.cos(u)+track('phase_1')[:n]*np.sin(u))
 return .9*track({16:'seal',19:'victory',20:'defeat'}[i])[:n]
def region(i):
 a,b={3:(.35,2.6),16:(0,5.5),17:(1.14,3.35),18:(.35,2.6),19:(.55,2.12),20:(0,4.5)}[i]
 return slice(round(a*R),round(b*R))
def control(i,x,m):
 t=time(lengths[i])
 r=region(i)
 x*=10**((levels(m[r])[0]-4.6-levels(x[r])[0])/20)
 for pos,vol in {16:[],17:[(.8,.52)],18:[(0,.6),(3.98,.42)],19:[(.3,.32),(2.2,.59)],20:[]}[i]:
  d=abs(t-pos)
  q=d<.065
  gain=vol/np.max(abs(x[q]))
  x*=(1+(gain-1)*np.interp(d,[0,.035,.17],[1,1,0]))[:,None]
 if i==19:x[round(2.46*R):]*=.64
 return x
def extra(i,c,j):
 folder=out/names[i];folder.mkdir(exist_ok=True)
 p=folder/(f'c{c}_{j}.ogg' if i in counts else f'c{c}.ogg')
 x=render(i,c,j)
 if i in scenes:
  m=music_for(i)
  x=control(i,x,m)
 else:
  target=catalog[i-4][3]
  x*=10**((target-levels(x)[0])/20)
  if i in events:
   t=time(lengths[i])
   delta=np.abs(t-events[i])
   g=abs(x).max()/np.max(abs(x[delta<.019]))
   x*=1+np.interp(delta,[0,.019,.032],[g*1.19-1,g*1.19-1,0])
  if i!=14:
   for _ in range(2):
    x=.70*np.tanh(x/.70)
    x*=10**((target-levels(x)[0])/20)
 for attempt in range(5):
  y=encode(p,x)
  v=stats(p,y)
  if v[5]>-1.24:x*=10**((-1.65-v[5])/20);continue
  if i in events and abs(v[4]-events[i]*1000)>29:
   x*=(1+.35*(abs(time(lengths[i])-events[i])<.023)).reshape((-1,)+(1,)*(x.ndim-1));continue
  if i in scenes:
   q=folder/f'c{c}_mix.ogg'
   z=encode(q,m+y)
   if levels(z)[1]>-1.15:x*=.89;continue
   plot(q,z)
  break
 plot(p,y)
 print(str(p.relative_to(out)),*[float(a) for a in v[4:9]],flush=True)


def make(idx,c,j):
 if idx>=4:return extra(idx,c,j)
 folder=out/names[idx];folder.mkdir(exist_ok=True)
 p=folder/(f'c{c}_{j}.ogg' if idx==0 else f'c{c}.ogg')
 x=render(idx,c,j)
 if idx==3:
  music=np.zeros_like(x)
  mus,r=sf.read(src/'shift_12.ogg')
  assert r==R
  music[R//4:R//4+len(mus)]=mus*.66
  region=slice(round(.35*R),round(2.6*R))
  desired=levels(music[region])[0]-4.5
  x*=10**((desired-levels(x[region])[0])/20)
  t=time(4)
  g=np.interp(t,[0,.07,.29,3.94,3.97,4],[1,1,0,0,1,1])
  for zone in [t<.25,t>3.94]:
   x[zone]*=(1+g[zone]*((.61 if zone[0] else .43)/abs(x[zone]).max()-1))[:,None]
 else:
  target=[-22,-19,-18][idx]
  x*=10**((target-levels(x)[0])/20)
  for _ in range(3):
   x=.75*np.tanh(x/.75)
   x*=10**((target-levels(x)[0])/20)
 for _ in range(4):
  y=encode(p,x)
  v=stats(p,y)
  if idx!=3 and abs(v[6]-target)>.25 and v[5]<-2.4 and _<3:x*=10**((target-v[6])/20);continue
  if v[5]<=-1.25:break
  x*=10**((-1.65-v[5])/20)
 print(p.name,v[4:9],flush=True)
 plot(p,y)
 if idx==3:
  mix=music+y
  q=folder/f'c{c}_mix.ogg'
  z=encode(q,mix)
  print(stats(q,z),'bed difference',round(levels(y[region])[0]-levels(music[region])[0],1),flush=True)
  plot(q,z)

def generate():
 parser=argparse.ArgumentParser()
 parser.add_argument('name',nargs='?',choices=names)
 parser.add_argument('candidate',nargs='?',type=int,choices=range(1,5))
 parser.add_argument('--page-only',action='store_true')
 args=parser.parse_args()
 if not args.page_only:
  for i,name in enumerate(names):
   if args.name and args.name!=name:continue
   for c in range(1,5):
    if args.candidate and c!=args.candidate:continue
    for j in range(1,counts.get(i,1)+1):make(i,c,j)



def page():
 head=['파일','길이 s','프레임','채널','타격 ms','dBTP','LUFS','앞 ms','뒤 ms','40–120 Hz','200–500 Hz','1–5 kHz','파열 ms','지속부 Δ LU']
 style="""*{box-sizing:border-box}body{margin:0;background:#080f19;color:#eef6fc;font:15px/1.45 system-ui;color-scheme:dark}main{max-width:1180px;margin:auto;padding:34px 4%}small,kbd,time,button,figcaption{font:12px monospace;letter-spacing:.04em}small,kbd,a{color:#63e7d3}h1{font-size:clamp(30px,5vw,48px);letter-spacing:-.05em;margin:6px 0}header,p,figcaption,time{color:#abbfd1}header,h2,figcaption,nav,h3{display:flex;align-items:center;gap:12px}header,figcaption{justify-content:space-between}header,nav{flex-wrap:wrap;margin-bottom:24px}button{background:#66ebd4;border:0;color:#071322;padding:11px 14px;border-radius:6px;cursor:pointer;font-weight:bold}section{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,430px),1fr));gap:15px}article{background:#101d2d;border:1px solid #24394e;border-radius:12px;padding:18px;min-width:0}article.active{border-color:#63e7d3}h2{font-size:19px;margin:0}time{margin-left:auto}kbd{background:#193343;padding:5px 8px;border-radius:4px}p{font-size:14px;margin:9px 0 14px}figure{margin:0 0 12px}img{width:100%;display:block;border-radius:5px}figcaption{margin-top:5px;font-size:11px}audio{width:100%;height:36px;display:block}h3{font-size:23px;margin:36px 0 12px}h3 button{margin-left:auto}button.alt{background:#203851;color:#e4eef5}button.sel{background:#ffcb78;color:#131c2a}nav{margin:12px 0}details{margin:15px 0;overflow:auto}summary{cursor:pointer;color:#abbfd1}table{width:100%;font:12px monospace;white-space:nowrap;border-collapse:collapse}th,td{padding:8px;text-align:right;border-bottom:1px solid #24394e}td:first-child,th:first-child{text-align:left}output{color:#ffcb78}aside{position:sticky;top:0;background:#080f19f5;z-index:2;padding:11px 0;border-bottom:1px solid #24394e}aside button{padding:7px 10px}a{text-decoration:none}h3{scroll-margin-top:90px}"""
 html=['<!doctype html><html lang="ko"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>파성거인 · 효과음 비교</title><style>'+style+'</style><main><small>MAYHEM　/　SIEGE GIANT　·　SOUND STUDIES　02</small><h1>파성거인 효과음</h1><header>44.1 kHz · OGG Vorbis　/　후보별로 재생하거나 한 종류씩 연속 비교하세요. 새 후보 17종을 먼저 배치했습니다.<a href="measurements.csv">측정표 CSV ↓</a></header><nav>'+''.join(f'<a href="#s{i}">{l}</a>' for i,l in enumerate(labels))+'</nav><aside><button onclick="stopAll()">■ 정지</button>　<output>각 유형에서 마음에 드는 후보를 표시하세요.</output></aside>']
 rows=[]
 html.append('<nav>'+''.join(f'<a href="#s{i}">{labels[i]}</a>' for i in range(4,21))+'</nav>')
 for idx in [*range(4,21),0,1,2,3]:
  name=names[idx]
  hint={4:'4개 변형',9:'50ms 간격 10회',14:'4초 루프 × 3'}.get(idx,'')
  if idx in chosen:hint='선택 완료 · C'+str(chosen[idx])
  html.append(f'<h3 id="s{idx}">{labels[idx]} <small>{hint}</small><button onclick="group({idx})">▶ 4개 비교</button></h3><section>')
  for c in range(1,5):
   paths=sorted((out/name).glob(f'c{c}*.ogg'))
   html.append(f'<article data-i="{idx}" data-c="{c}"><h2><kbd>C{c}</kbd>{titles[idx][c-1]}<time>{lengths[idx]:.2f} s</time></h2><p>{desc[idx][c-1]}</p>')
   buttons=[]
   for j,p in enumerate(paths):
    x,r=sf.read(p)
    v=stats(p,x)
    assert r==R and v[1]==lengths[idx] and v[3]==(2 if idx in scenes else 1) and v[5]<=-1 and v[7]<=5,v
    if idx in events and not j:assert abs(v[4]-1000*events[idx])<=30,v
    at=round(1000*(len(x)-1323+np.argmax(abs(x[-1323:]).max(axis=1)))/R,2) if idx in [3,18] else ''
    delta=''
    if idx in scenes and not j:
     reg=region(idx)
     delta=round(levels(x[reg])[0]-levels(music_for(idx)[reg])[0],1)
    v+=[at,delta]
    label=('변형 '+str(j+1)) if idx in counts else ('합본' if j else '단독') if idx in scenes else '재생'
    rows.append(v)
    label=('변형 '+str(j+1)) if not idx else ('합본' if j else '단독') if idx==3 else '재생'
    buttons.append(f'<button class="play" data-src="{v[0]}" data-v="{v[4]} ms · {v[5]} dBTP · {v[6]} LUFS">▶ {label}</button>')
   a=rows[-len(paths)]
   html.append(f'<figure><img src="{paths[0].relative_to(out).with_suffix(".png").as_posix()}" alt="파형 및 스펙트로그램"><figcaption><span>{a[4]} ms · {a[5]} dBTP · {a[6]} LUFS</span><a href="{a[0]}" download>OGG ↓</a></figcaption></figure><audio controls preload="none" src="{a[0]}"></audio><nav>'+''.join(buttons)+('<button class="alt series">연속 재생</button>' if idx in [0,4,9,14] else '')+'<button class="alt choose">선택</button></nav></article>')
  html.append('</section>')
 with open(out/'measurements.csv','w',encoding='utf-8-sig',newline='') as f:csv.writer(f).writerows([head]+rows)
 html.append('<details><summary>전체 측정값 펼치기</summary><p>OGG 디코딩 기준. 타격은 최대 절댓값 시각, 앞뒤 무음은 −60 dBFS 기준, 대역 에너지는 전체 대비 dB입니다. 파열은 끝 30ms의 최대점입니다.</p><table>'+''.join('<tr>'+''.join(f'<td>{v}</td>' for v in row)+'</tr>' for row in [head]+rows)+'</table></details><p>선택은 이 페이지에서만 유지됩니다. 위에 표시된 번호를 채팅에 알려 주세요.</p>')
 html.append("""<script>
const cards=[...document.querySelectorAll('article')],chosen={0:4,1:3,2:1,3:1},labels=['돌주먹', '충돌', '낙석', '전환2', '발걸음', '준비', '내려찍기', '돌진', '질주', '솟구침', '던지기', '갑옷', '갑옷파괴', '벽', '핵', '예고', '등장', '해제', '전환3', '승리', '패배']
let timers=[],ctx,live=[],generation=0
function stopAll(){generation++;timers.forEach(clearTimeout);timers=[];live.forEach(n=>n.stop());live=[];for(let a of cards){a.querySelector('audio').pause();a.classList.remove('active')}}
function show(a,b){a.classList.add('active');a.querySelector('img').src=b.dataset.src.replace('.ogg','.png');a.querySelector('span').textContent=b.dataset.v;a.querySelector('a').href=b.dataset.src;let u=a.querySelector('audio');if(u.getAttribute('src')!==b.dataset.src)u.src=b.dataset.src}
function play(a,b){stopAll();show(a,b);let u=a.querySelector('audio');u.currentTime=0;u.play()}
async function series(cards){
 stopAll();const gen=generation;ctx??=new AudioContext();await ctx.resume()
 let list=cards.flatMap(a=>[...a.querySelectorAll('.play')].map(b=>[a,b]))
 let idx=+cards[0].dataset.i,dt=({4:.6,9:.05,14:4})[idx]||1.1
 if(idx===9)list=Array.from({length:10},(_,i)=>list[i%3])
 if(idx===14)list=Array(3).fill(list[0])
 let decoded=await Promise.all(list.map(([a,b])=>ctx.decodeAudioData(Uint8Array.from(atob(samples[b.dataset.src]),v=>v.charCodeAt(0)).buffer)))
 if(gen!==generation)return
 let t=ctx.currentTime+.06
 list.forEach(([a,b],i)=>{let n=ctx.createBufferSource();n.buffer=decoded[i];n.connect(ctx.destination);n.start(t+i*dt);live.push(n);timers.push(setTimeout(()=>{cards.forEach(z=>z.classList.remove('active'));show(a,b)},60+1000*dt*i))})
 live.at(-1).onended=()=>{if(gen===generation)stopAll()}
}
function group(i){
 const set=cards.filter(a=>+a.dataset.i===i)
 if(i===0||i===4)return series(set)
 stopAll();let gen=generation
 function next(j){if(j===set.length||gen!==generation)return;let a=set[j],b=[...a.querySelectorAll('.play')].at(-1);show(a,b);let u=a.querySelector('audio');u.currentTime=0;u.addEventListener('ended',()=>{if(gen===generation)timers.push(setTimeout(()=>next(j+1),280))},{once:true});u.play()}
 next(0)
}
cards.forEach(a=>{
 let u=a.querySelector('audio')
 u.onplay=()=>{if(live.length||!a.classList.contains('active')){stopAll();a.classList.add('active');u.play()}}
 u.onended=()=>a.classList.remove('active')
 a.querySelectorAll('.play').forEach(b=>b.onclick=()=>play(a,b))
 let r=a.querySelector('.series');if(r)r.onclick=()=>series([a])
 if(chosen[a.dataset.i]==a.dataset.c)a.querySelector('.choose').classList.add('sel');a.querySelector('.choose').onclick=()=>{let {i,c}=a.dataset;chosen[i]=c;cards.forEach(z=>z.querySelector('.choose').classList.toggle('sel',chosen[z.dataset.i]===z.dataset.c));document.querySelector('output').textContent=labels.map((v,j)=>v+' '+(chosen[j]?'C'+chosen[j]:'—')).join('　')}
})
const samples="""+json.dumps({p.relative_to(out).as_posix():__import__('base64').b64encode(p.read_bytes()).decode() for ii in [0,4,9,14] for p in (out/names[ii]).glob('*.ogg')})+'</script></main></html>')
 (out/'index.html').write_text(''.join(html),encoding='utf8')
if __name__=='__main__':
 generate()
 page()
