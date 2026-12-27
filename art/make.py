import sys,cv2,numpy as np
from PIL import Image,ImageDraw,ImageFont
O=sys.argv[1]; rng=np.random.default_rng(3)
src=np.array(Image.open(O+'/crop.png').convert('RGB'))
H,W=src.shape[:2]
top=[(66,640),(65,585),(80,505),(98,470),(112,430),(133,398),(145,378),(195,360),(215,340),(260,318),(330,302),(420,291),(415,272),(425,250),(445,237),(480,233),(499,239),(520,223),(600,166),(690,113),(715,103),(765,92),(800,70),(835,59),(900,60),(980,74),(1060,78),(1200,84),(1220,70),(1245,64),(1310,70),(1380,88),(1440,112),(1485,137),(1530,160),(1552,185),(1580,240),(1603,300),(1615,326),(1635,345),(1645,385),(1643,480),(1640,600),(1632,650)]
bot=[(1620,690),(1612,760),(1590,812),(1555,834),(1510,831),(1470,812),(1448,780),(1300,800),(1160,822),(1148,860),(1118,920),(1070,960),(1010,970),(960,955),(925,920),(903,866),(830,872),(600,872),(400,860),(335,866),(250,862),(190,838),(150,805),(95,775),(73,745)]
poly=np.array(top+bot,np.int32)
base=np.zeros((H,W),np.uint8); cv2.fillPoly(base,[poly],255)
k=lambda n:cv2.getStructuringElement(cv2.MORPH_ELLIPSE,(n,n))
inn=cv2.erode(base,k(17)); out=cv2.dilate(base,k(15))
gc=np.where(inn>0,cv2.GC_FGD,np.where(out==0,cv2.GC_BGD,np.where(base>0,cv2.GC_PR_FGD,cv2.GC_PR_BGD))).astype(np.uint8)
cv2.grabCut(src[:,:,::-1].copy(),gc,None,np.zeros((1,65)),np.zeros((1,65)),4,cv2.GC_INIT_WITH_MASK)
m=np.where((gc==1)|(gc==3),255,0).astype(np.uint8)
m[690:]=base[690:]                              # dark tyres on dark road: trust the outline
m=cv2.morphologyEx(cv2.morphologyEx(m,cv2.MORPH_CLOSE,k(13)),cv2.MORPH_OPEN,k(13))
m=np.clip((cv2.GaussianBlur(m,(0,0),4).astype(np.float32)/255-.55)/.3,0,1)
img=src.astype(np.float32)/255
# leftovers of the old scenery: seen through the roof rails, and a sliver along the tail
yg,xg=np.mgrid[0:H,0:W]; warm=np.clip((src[...,0].astype(np.float32)-src[...,2]-8)/14,0,1)
gap=np.zeros((H,W),np.float32)
for g in([(798,90),(840,73),(905,71),(990,80),(830,85)],[(1240,101),(1262,80),(1310,81),(1372,98),(1468,134),(1400,121),(1300,100)]): cv2.fillPoly(gap,[np.int32(g)],1.)
rail=cv2.GaussianBlur(warm*gap,(0,0),1.2)[...,None]
img=img*(1-rail)+np.array([.10,.11,.13])*rail
near=np.clip(1-cv2.erode(m,k(15)),0,1); tail=(near*(xg>1560)*(yg>400)).astype(np.float32)[...,None]
img=img*(1-tail)+img.min(2,keepdims=True)*.55*tail
# plate
pl=Image.new('RGB',(660,180),(236,238,240)); d=ImageDraw.Draw(pl); d.rounded_rectangle((4,4,655,175),14,outline=(30,32,36),width=7)
d.text((330,88),'CAPTIVA',font=ImageFont.truetype('C:/Windows/Fonts/bahnschrift.ttf',118),fill=(22,24,28),anchor='mm')
M=cv2.getPerspectiveTransform(np.float32([(0,0),(660,0),(660,180),(0,180)]),np.float32([(199,726),(421,749),(416,813),(196,785)]))
pa=cv2.warpPerspective(np.ones((180,660),np.float32),M,(W,H),flags=cv2.INTER_AREA)[...,None]
img=img*(1-pa)+cv2.warpPerspective(np.asarray(pl,np.float32)/255,M,(W,H),flags=cv2.INTER_AREA)*pa
# night grade: contrast, cool shadows, warm rim from behind
l=img.mean(2,keepdims=True); img=l+(img-l)*.75
img=np.clip(img,0,1)**1.45*np.array([.84,.92,1.10])*1.12
yy=np.linspace(0,1,H)[:,None,None]; img*=1.08-.38*yy
edge=np.clip(m-cv2.GaussianBlur(np.roll(m,(9,-5),(0,1)),(0,0),6),0,1)[...,None]*(yy<.36)
img+=edge*np.array([1,.62,.34])*.55
gold=((src[...,0].astype(int)-src[...,2])>70)&(m>0); 
sharp=img+(img-cv2.GaussianBlur(img,(0,0),2.2))*.5; img=np.clip(sharp,0,1)
# canvas
CW,CH,s,ox,oy=1360,780,.70,150,85
A=np.float32([[s,0,ox],[0,s,oy]])
def put(a): return cv2.warpAffine(cv2.GaussianBlur(a,(0,0),.55),A,(CW,CH),flags=cv2.INTER_LINEAR)
P=lambda x,y:(x*s+ox,y*s+oy)
rgb,al=put(img.astype(np.float32)),put(m)
sh=np.zeros((CH,CW),np.float32); q=[P(*p) for p in[(60,770),(900,850),(1640,740),(1660,860),(1100,1000),(850,985),(160,880)]]
cv2.fillPoly(sh,[np.int32(q)],1.); sh=np.clip(cv2.GaussianBlur(sh,(0,0),14)*.95,0,1)
a=al+sh*(1-al); car=np.dstack([rgb*(al/np.maximum(a,1e-4))[...,None],a])
Image.fromarray((np.clip(car,0,1)*255).astype(np.uint8)).save(O+'/car.png')
# lights
Y,X=np.mgrid[0:CH,0:CW].astype(np.float32); L=np.zeros((CH,CW,3),np.float32)
def glow(x,y,r,c,p,ax=1.):
    x,y=P(x,y); dd=np.hypot((X-x)/ax,Y-y)/r; L[:]+=(np.exp(-dd*3.2)*p*np.clip(1-dd,0,1))[...,None]*np.array(c)
cool=(.86,.94,1.)
for x,y,r,p in[(764,474,210,.95),(690,478,70,.45),(140,440,170,.9),(762,697,70,.6),(84,625,60,.5)]: glow(x,y,r,cool,p)
glow(764,474,330,cool,.28,2.2) ; L[:]*=1
for x,y,w in[(764,474,330),(140,440,240)]:
    x,y=P(x,y); L+=(np.exp(-np.abs(X-x)/w*3)*np.exp(-((Y-y)/1.6)**2)*.55)[...,None]*np.array(cool)
led=np.zeros((CH,CW),np.float32)
for ln in([(640,522),(720,524),(800,526),(880,520),(903,500),(908,445)],[(118,478),(150,470),(172,440)]):
    cv2.polylines(led,[np.int32([[v*8 for v in P(*p)] for p in ln])],False,1.,3,cv2.LINE_AA,3)
L+=(led+cv2.GaussianBlur(led,(0,0),5)*2)[...,None]*np.array(cool)
gy=P(0,930)[1]; L+=(np.exp(-((X-P(330,0)[0])/210)**2-((Y-gy)/26)**2)*.20)[...,None]*np.array(cool)
fade=np.clip(np.minimum.reduce([X,CW-X,Y,CH-Y])/130,0,1); fade=fade*fade*(3-2*fade); L=np.clip(L,0,1)*fade[...,None]
la=L.max(2); Image.fromarray((np.dstack([L/np.maximum(la,1e-3)[...,None],la]).clip(0,1)*255).astype(np.uint8)).save(O+'/lights.png')
# background
w,h,hz=1920,1080,690
Y,X=np.mgrid[0:h,0:w].astype(np.float32); t=np.clip(Y/hz,0,1)[...,None]
stops=[(0,(4,7,16)),(.45,(9,18,38)),(.78,(28,40,72)),(.93,(120,72,78)),(1,(236,140,74))]
bg=np.dstack([np.interp(t[...,0],[a for a,_ in stops],[c[i] for _,c in stops]) for i in range(3)])/255
sun=np.exp(-(((X-1350)/620)**2+((Y-hz)/170)**2)); bg+=sun[...,None]*np.array([.55,.30,.12])
def ridge(y0,amp,seed,col,mix):
    r=np.random.default_rng(seed); x=np.arange(w); y=np.zeros(w)
    for o in range(1,9): y+=np.interp(x,np.linspace(0,w,3*2**o//2+2),r.normal(size=3*2**o//2+2))*amp/1.75**o
    mk=np.clip(Y-(y0-np.abs(y)*1.2-amp*.2)[None,:]+.5,0,1)[...,None]*(Y<hz)[...,None]
    return bg*(1-mk)+mk*(np.array(col)/255*(1-mix*t**6)+np.array([.55,.30,.2])*mix*t**6)
bg=ridge(hz-20,120,5,(24,30,54),.45); bg=ridge(hz,62,11,(10,14,28),.2)
g=np.clip((Y-hz)/(h-hz),0,1)[...,None]
road=np.array([34,38,54])/255*(1-g)+np.array([5,6,11])/255*g; road=road+np.exp(-g*9)*np.exp(-((X-1350)/700)**2)[...,None]*np.array([.42,.22,.12])
road*=1+rng.normal(0,.07,(h,w,1))
bg=np.where((Y>=hz)[...,None],road,bg)
# long-exposure light trails along the road
for n,(y1,y2,c,p) in enumerate([(716,860,(1,.72,.38),.8),(722,890,(1,.80,.5),.55),(706,800,(1,.18,.12),.9),(710,822,(1,.22,.14),.55),(702,770,(1,.3,.16),.5),(728,930,(.75,.88,1),.35)]):
    x=np.linspace(-20,1940,240); u=(1940-x)/1960; y=y1+(y2-y1)*u**2.1
    wd=.6+3.2*u**1.5; big=np.zeros((h*2,w*2),np.uint8)
    ed=np.concatenate([np.stack([x,y-wd/2],1),np.stack([x,y+wd/2],1)[::-1]])
    cv2.fillPoly(big,[np.int32(ed*2*16)],255,cv2.LINE_AA,4)
    tr=cv2.resize(big,(w,h),interpolation=cv2.INTER_AREA).astype(np.float32)/255*np.interp(np.arange(w),x,.25+.75*u)[None,:].astype(np.float32)
    tr=tr+cv2.GaussianBlur(tr,(0,0),7)*1.6+cv2.GaussianBlur(tr,(0,0),26)*1.8
    bg+=tr[...,None]*np.array(c)*p*.55
bg*=(1-.35*np.clip(np.hypot((X-960)/1250,(Y-560)/760),0,1)**3)[...,None]
bg+=rng.normal(0,.006,(h,w,1))
Image.fromarray((np.clip(bg,0,1)*255).astype(np.uint8)).save(O+'/bg.png')
# mock
bgI=Image.open(O+'/bg.png').convert('RGBA')
for f in('car','lights'):
    i=Image.open(f'{O}/{f}.png'); i=i.resize((1152,int(1152*CH/CW)),Image.LANCZOS); bgI.alpha_composite(i,(768,1080-30-i.height))
d=ImageDraw.Draw(bgI); F=lambda n,z:ImageFont.truetype(f'C:/Windows/Fonts/{n}.ttf',z)
d.text((70,300),'Xin chào',font=F('segoeuil',52),fill=(255,205,150)); d.text((66,360),'Anh Huệ',font=F('segoeuib',140),fill='white'); d.text((70,560),'Thượng lộ bình an, vạn dặm như ý!',font=F('segoeui',46),fill='white')
bgI.convert('RGB').save(O+'/mock.png')
