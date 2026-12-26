from pathlib import Path
from PIL import Image,ImageDraw,ImageFont,ImageChops
root=Path(__file__).resolve().parents[1]
icons=root.parent/'icons'
jobs='knight gladiator assassin blood_knight brawler destroyer lancer captain marksman elementalist chronomancer priest summoner engineer'.split()
aug='aid_shield guardian_angel battle_standard mending_mist shield_beacon swift_order life_link spirit_bond'.split()
def read(path,size):
 a=Image.open(path)
 assert a.mode=='RGBA' and a.size==size and a.getbbox(),path
 assert set(a.getchannel('A').tobytes())=={0,255},path
 return a
def sheet(folder,ids,cols,w,h,scale):
 sheet=Image.new('RGB',(cols*w,h*((len(ids)+cols-1)//cols)),'#24232e')
 draw=ImageDraw.Draw(sheet)
 font=ImageFont.load_default(size=15)
 unique=[set() for _ in range(3)]
 for i,k in enumerate(ids):
  x,y=i%cols*w,i//cols*h
  draw.rectangle((x+3,y+3,x+w-4,y+h-4),'#3c3c48')
  draw.text((x+w//2,y+h-17),k,font=font,anchor='mm',fill='#faf2dc')
  if folder==root:
   a=read(root/f'armor_{k}.png',(64,32))
   allowed=Image.new('L',a.size)
   for u,v,r,t in [(20,16,36,20),(44,16,52,20),(16,20,40,32),(40,20,56,32)]:
    allowed.paste(255,(u,v,r,t))
   assert not ImageChops.subtract(a.getchannel('A'),allowed).getbbox(),k
   parts=[read(root/f'item_{k}.png',(16,16))]
   for back in (False,True):
    u,v=(32,52) if back else (20,44)
    torso=a.crop((u,20,u+8,32))
    arm=a.crop((v,20,v+4,32))
    assert torso.getbbox() and arm.getbbox()
    view=Image.new('RGBA',(16,16))
    view.paste(torso,(4,2))
    view.paste(arm if not back else arm.transpose(0),(0,2))
    view.paste(arm.transpose(0) if not back else arm,(12,2))
    parts.append(view)
  else:parts=[read(icons/f'{k}.png',(16,16))]
  for j,part in enumerate(parts):
   assert part.tobytes() not in unique[j],k
   unique[j].add(part.tobytes())
   big=part.resize((16*scale,)*2,0)
   sheet.paste(big,(x+(2*j+1)*w//(2*len(parts))-8*scale,y+7),big)
 sheet.save(folder/'contact_sheet.png')
 print(len(ids),'passed',folder.name)
sheet(root,jobs,2,336,132,6)
sheet(icons,aug,4,160,168,8)
