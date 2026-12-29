import numpy as np
from scipy.ndimage import gaussian_filter, zoom, map_coordinates
from PIL import Image
W,H=900,1950
def noise(seed,base,octs=6,g=0.52,ridge=False):
    r=np.random.default_rng(seed); out=np.zeros((H,W)); a=1; tot=0
    for o in range(octs):
        n=base*2**o; ny=int(n*H/W)+4; nx=n+4
        z=zoom(r.random((ny,nx)),(H/(ny-3),W/(nx-3)),order=3)[:H,:W]
        if ridge: z=1-np.abs(2*z-1)
        out+=a*z; tot+=a; a*=g
    out/=tot; return (out-out.min())/(out.max()-out.min())
def warp(f,dx,dy,k):
    y,x=np.mgrid[0:H,0:W].astype(float)
    return map_coordinates(f,[y+(dy-.5)*k,x+(dx-.5)*k],order=1,mode='reflect')
sm=lambda x,a,b:(lambda t:t*t*(3-2*t))(np.clip((x-a)/(b-a),0,1))
y,x=np.mgrid[0:H,0:W].astype(float); u=(x-W/2)/W; v=(y-H/2)/W
w1,w2=noise(1,2),noise(2,2)
cl=warp(noise(3,3,7),w1,w2,520); rd=warp(noise(4,3,7,.55,True),w2,w1,420); du=warp(noise(5,4,7,.58,True),w1,w2,360)
# banda diagonal tipo Vía Láctea
ang=.42; d=u*np.cos(ang)+v*np.sin(ang)+0.16*(w1-.5)
band=np.exp(-(d/.34)**2)
gas=sm(cl,.44,.90)*(.10+1.2*band); fil=sm(rd,.55,.95)**1.6*(.2+band)
dust=sm(du,.52,.86)*np.exp(-(d/.26)**2)
c=lambda h:np.array([int(h[i:i+2],16) for i in (0,2,4)])/255.
img=np.zeros((H,W,3))+c('060507')
img+=gas[...,None]*c('7a4714')*.80
img+=(gas**2.2)[...,None]*c('eda94e')*.85
img+=(fil)[...,None]*c('f0cf96')*.38
cold=sm(noise(9,2,5),.5,.9)*(1-band)                # humo gris frío lejos de la banda
img+=cold[...,None]*c('2b2733')*.6
img*=(1-.80*dust)[...,None]
core=np.exp(-((u/.34)**2+(v/.5)**2)); img+=(core*gas)[...,None]*c('ffe2b0')*.22
# estrellitas fijas
r=np.random.default_rng(12); st=np.zeros((H,W))
n=4200; px=r.integers(0,W,n); py=r.integers(0,H,n); st[py,px]=r.random(n)**4*1.7*(.5+band[py,px])
img+=(st+gaussian_filter(st,1.0)*2.2)[...,None]*c('fff0d8')
img=1-np.exp(-1.45*img); img=img**1.12; vg=1-.42*np.clip((u**2*1.2+v**2*.5)/.7,0,1); img*=vg[...,None]
img+=(r.random((H,W,1))-.5)/170
Image.fromarray((np.clip(img,0,1)*255).astype('uint8')).save('nebula.png')
# capa cercana: jirones con transparencia para el paralaje
nr=sm(warp(noise(21,3,6,.5,True),w2,w1,600),.60,.97)**1.5*(.15+.9*np.exp(-((u*np.cos(-.5)+v*np.sin(-.5))/.42)**2))
A=np.clip(nr*.55,0,1); rgb=np.zeros((H,W,4)); rgb[...,:3]=c('e2b878'); rgb[...,3]=A
Image.fromarray((rgb*255).astype('uint8')).resize((540,1170),Image.LANCZOS).save('bruma.png')
# de día: pergamino con la misma nebulosa en tinta dorada
b=c('faf6ee')*np.ones((H,W,3)); m=np.clip(gas*.55+fil*.35,0,1)*(1-.6*dust); b=b*(1-.34*m[...,None])+c('c99b58')*.34*m[...,None]
b-=((st>.35)*.25)[...,None]
Image.fromarray((np.clip(b,0,1)*255).astype('uint8')).resize((720,1560),Image.LANCZOS).save('nebula_dia.png')
