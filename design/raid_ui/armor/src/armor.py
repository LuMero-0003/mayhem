from PIL import Image,ImageDraw,ImageFont
from pathlib import Path
root=Path(__file__).resolve().parents[1]
icons=root.parent/'icons'
icons.mkdir(exist_ok=True)
gold='673519 b46720 eaa431 ffd669 fff4ad'
iron='334066 6475a2 99add6 cedffa f5fbff'
hide='49241f 7b4027 ae6232 dc9052 f4c88a'
red='530e24 92132a c52432 ff5140 ffa37a'
black='151122 261d34 413149 60465b 88657a'
bone='685042 ac9071 dcc391 ffe7b3 ffffee'
jobs=[]
def art(name,base,accent,detail,front,back,sleeve,side=None):
 jobs.append(name)
 pal=dict(zip('012345abcdeABCDE*.',('100d1b '+base+' '+accent+' '+detail+' ffffff 000000').split()))
 def color(c):return '#'+pal[c]+('00' if c=='.' else 'ff')
 a=Image.new('RGBA',(64,32))
 def stamp(dest,x,y,rows,w):
  for j,row in enumerate(rows):
   assert len(row)==w,(name,row,w)
   for i,c in enumerate(row):dest.putpixel((x+i,y+j),Image.new('RGBA',(1,1),color(c)).getpixel((0,0)))
 f,b,s=front.split(),back.split(),sleeve.split()
 assert len(f)==len(b)==12
 stamp(a,20,20,f,8)
 stamp(a,32,20,b,8)
 sides=side.split() if side else [r[0]*2+t[-1]*2 for r,t in zip(f,b)]
 assert len(sides)==12
 stamp(a,16,20,[r[::-1] for r in sides],4)
 stamp(a,28,20,([r[-1]*2+t[0]*2 for r,t in zip(f,b)] if not side else sides),4)
 stamp(a,20,16,[b[0][::-1]]*2+[f[0]]*2,8)
 stamp(a,28,16,[b[-1][::-1]]*2+[f[-1]]*2,8)
 if s:
  stamp(a,44,16,[s[0]]*4,4)
  for x,rows in [(44,s),(52,s),(40,[r[0]+r[1]*2+r[0] for r in s]),(48,[r[-1]*4 for r in s])]:
   stamp(a,x,20,rows if x!=52 else [r[::-1] for r in rows],4)
 a.save(root/f'armor_{name}.png')
 # Inventory silhouette. Preserve the small heraldic designs at native resolution.
 item=Image.new('RGBA',(16,16))
 cap=['.43a','.32b','..23'] if name=='assassin' else s[:5]
 for j,row in enumerate(f):
  if j==0:row=row[:1]+'.'*6+row[-1:]
  if j==1:row=row[:2]+'....'+row[-2:]
  if j==2:row=row[:3]+'..'+row[-3:]
  if j==11:row='.'+row[1:-1]+'.'
  stamp(item,4,2+j,[row],8)
 for right in [False,True]:
  shoulder=cap
  if name=='gladiator':shoulder=['.DEd','EDCc','DCBb','CBAa','BAa1'] if right else ['..cb','..ba']
  if name=='elementalist':shoulder=['.EDC','EDCB','DCBA','CBA1'] if right else ['.edc','edcb','dcba','cba1']
  for j,r in enumerate(shoulder):
   r=r[:2] if j>=4 else r[:3]
   if j==0:r='.'+r[1:]
   if right:r=r.translate(str.maketrans('543edED','432dcDC'))
   for i,c in enumerate(r):
    if c!='.':stamp(item,13-i if right else 2+i,2+j,[c],1)
 mask=item.getchannel('A')
 for y in range(1,15):
  for x in range(1,15):
   if not mask.getpixel((x,y)) and any(mask.getpixel((x+u,y+v)) for u,v in [(1,0),(-1,0),(0,1),(0,-1)]):
    stamp(item,x,y,['0'],1)
 item.save(root/f'item_{name}.png')

art('knight',iron,'0c2159 153d86 245ebe 428cf2 8bcaff',gold,
'43....34 54A..A43 4DEBBED3 354dc442 245dc332 123cc221 C4DccD3B 233cb222 122cb111 ABCCCCBA 23CcbC21 12CbaC11',
'33444433 45CDDC54 3Cdcbbc3 2Cddcbc2 2Cdccbc2 1Cccbbb1 3Cccbbb2 2Cccbbb2 1Cbcabb1 ABCbabbA 23Cbabb2 12BCCCB1',
'4554 5443 4332 3221 DCCB 1121 3432 2321 BBBA',
'3343 4444 3333 2332 1221 1111 3432 2322 1211 BCCB 2322 1211')
art('gladiator',hide,red,gold,
'ba....CD cb1..CDD 1cbAACCB 3DcbDDD3 3CBcbBC2 2BAAcbB1 1BCCBcb1 2CBABCcb 1BAAABCb 122DD221 acbDDbca bbcaabbb',
'abbbbbba bccdddcb 1accdca1 32accb23 321ba123 221cb122 21cb1122 1cb12222 cb122221 b23DC321 abbcbbba bcbaabbb',
'..32 ..21 ..CB')
art('assassin','180e27 29133f 40205a 69338d a65bcb','39124e 692192 9830c2 d65af5 f6b0ff',iron,
'54....44 3c4..4b3 23d33c32 122bb221 1321a231 12332AC1 112AC211 1AC21121 12112211 233CC332 111AA111 2b2112b2',
'45555543 3c4444b3 23444432 12333321 13122131 12A11A21 112AA211 1AA112A1 11122111 23333332 11111111 2b2112b2','..32 ...1',
'3333 2322 1211 1111 1221 1AA1 1211 1111 1111 2332 1111 2212')
art('blood_knight',black,red,iron,
'43....34 24b..b42 3A4aa4A3 2b2dd2b2 32c*ed23 231dd132 1b3cc3b1 b21bb12b 122aa221 32b33b23 21a22a12 1b2112b1',
'34433443 23abba32 322cc223 2b1bb1b2 12bccb21 2c2bb2c2 b23bb32b 122aa221 211bb112 33222233 22a11a22 1b2112b1',
'4543 4322 3c12 b2b1 21a1 3322 2b11 1211')
art('brawler','682318 b34111 ec660b ff9822 ffcc50','635056 b3a6a2 e6dcd1 fff4e0 ffffff',black,
'4d....d4 53d..dc3 44cdde33 344ddc32 343cd332 33cd3432 2cd33432 2c334332 ABBAABBA AAACBAAA 34A3A332 23A3A322',
'34cddc43 344cc443 35344332 34433432 34323332 33233232 23343332 23433322 ABBBBBBA AAAAAAAA 23433432 23323322',
'4544 5433 4342 3332 2cc2')
art('destroyer','341e21 5e3831 8f5740 bc8050 ebaf70',iron,gold,
'43....34 54411443 4E3143E3 33301332 23330332 11112111 4D4431D3 33332132 22231222 11111111 34C33C32 22222221',
'34444443 4D3223D3 33322333 33122333 23122332 11111111 4D4334D3 33323333 22323222 11111111 34C22C43 22211222',
'4554 5E43 4431 3312 2221 1111 4D43 3332 2221',
'3443 4343 3D33 3333 2222 1111 4444 3D33 2222 1111 3433 2222')
art('lancer','043037 04565a 078886 12bcae 6cf1cf',iron,gold,
'4b....b4 c53..34c 3dCDDCd3 34c33c32 243cc332 13322321 b242232b 2b3333b2 12bbbb21 22BCCB22 3c4332c2 2c3222c1',
'34444443 4ddccdd4 34454332 23544332 23444332 23443322 2343322b 234322b2 23422b21 2322bB22 322b2222 22b22221',
'4554 d443 c332 b221 1221 3432 cccb')
art('captain','091532 112954 184584 2872b4 6eb7ed',gold,iron,
'43....34 3d2..2d3 23dEEd32 233dd332 23d33d32 23333332 23d33d32 23333332 23d33d32 aaacdaaa 23b22b32 22b11b22',
'33444433 3cddddc3 22333322 23433432 23333332 22333322 22333322 22233222 22222222 aaabbaaa 23322332 22311322',
'deed dccc bbbb caca 1221 2332 2332 2322 2221 dccb 2221')

art('marksman','152d10 315514 56831c 8dbb29 c8e549',hide,bone,
'43....34 54a..a44 34dccbD3 2343bDE2 2433DEb2 233DE332 23cb3432 2cb33332 cb233322 abbDCbba 231AD132 32122123',
'45444454 34555443 23444332 12b33b21 2D3bb332 DEDcb332 3Dcb3b32 3cb333b2 cb33333b abbccbba 23233232 32122123',
'4543 4432 3321 abba')
art('elementalist','24132f 432456 633370 915497 bc87aa','7e191a c8370d ff680d ffaf0f fff479','102e76 065bc2 039ef1 38dafa b8ffff',
'dc....CD cda..ADC bcd**DCB cdb*ECBD bdce*DCB cbde*CBD bcd*EDCB cdb*EDBC bcde*DCB 112**211 cdb*ECBD bdce*DCB',
'DCBAabcd CDBAabdc BDCEedcb CBDEedbc BDC**dcb CBD**dbc BCD**dcb DBC**cbd BCD**dcb 112**211 CDB**bdc BDC**cdb',
'5453 4332 3221 2332 3432 2321 1221 4554 2332',
'3323 2332 3222 2332 3222 2332 3222 2332 3222 1111 2332 3222')
art('chronomancer','191336 2a1d59 46358a 7454bc ae94ef',gold,iron,
'54....45 34b..b43 23cddc32 3d1E11c3 2c1E11b2 2c1EEEb2 3b1221b3 23bccc32 232bb232 2b3cc3b2 3b2112b3 2b3113b2',
'44555544 34455443 23444432 32344323 23b33b32 233bb332 232cc232 22b33b22 2b3333b2 2bccccb2 32b33b23 233bb332',
'4543 3432 dccb 2321 2332 3432 2321 3432 4cc3 3bb2')
art('priest','796372 b6a2a1 d8cdc1 f7f0df ffffff',gold,iron,
'5c....c5 5dc..cd4 4c4cc4c3 44b44b43 3cbddbc3 3cbccbc3 44b44b43 4c4cc4c3 4c4554c3 cddccddc 4c4334c3 3c4334c3',
'45555554 4dccccd4 44d44d43 444dd443 444cc443 45d44d53 4d4554d3 44455443 43455433 cddccddc 43455433 43455433',
'5554 5543 dccb 4543 4543 4443 3443 4554 dddc bbba')
art('summoner','091e1b 0d3829 165333 298048 5ab748','004831 03995a 08d987 65ffc1 dbffdc',bone,
'54....45 35b..b53 234bb432 1DD22DD1 12b11b21 1b1dd1b1 12bdcb21 121cc121 1CD11DC1 231bb132 231aa132 3b2112b3',
'45555554 34555543 23444432 12344321 11233211 12b22b21 1b1bb1b1 121cc121 112bb211 231aa132 23122132 3b2112b3',
'4543 3432 2321 CDDC 1221 1221 2321 3bb2 2ba1')
art('engineer','59251b 933e1d c36225 e78c3c ffc66b',hide,'193250 286598 36abdf 98efff f6ffff',
'4b....b4 5c3..3c4 4D3443D3 3b4114b2 3b1*D1b2 2b1DC1b2 1bc11cb1 abbccbba b5bbbb5b bbcbbcbb abbaabba abbbbbba',
'34AAAA43 4c4DD4c4 33155133 15144151 14411441 b41AA14b b41AA14b 14411441 15144151 abbbbbba abbaabba abbbbbba',
'4554 5433 3A43 4322 2111 abba')
if __name__=='__main__':
 print(len(jobs),'sets')

