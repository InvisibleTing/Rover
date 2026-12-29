"""Rover · sonido de la entrada: succión, boom sónico doble y retumbo. Sin campanas ni vidrio."""
import numpy as np, wave
from scipy.signal import butter, sosfilt, fftconvolve
SR=48000; N=int(SR*4.9); t=np.arange(N)/SR; r=np.random.default_rng(3); B=1.25
def bp(x,lo,hi,o=2): return sosfilt(butter(o,[lo,hi],'band',fs=SR,output='sos'),x)
def lp(x,f,o=2): return sosfilt(butter(o,f,'low',fs=SR,output='sos'),x)
def hp(x,f,o=2): return sosfilt(butter(o,f,'high',fs=SR,output='sos'),x)
n=lambda: r.standard_normal(N)
at=lambda x,s: np.concatenate([np.zeros(int(s*SR)),x])[:N]
c=np.maximum(t,0)
# viento del espacio
amb=lp(n(),240,2)*np.minimum(1,t/.6)*np.exp(-np.maximum(0,t-1.1)*6)*.9
# succión: ruido que sube y se corta en seco 40 ms antes
s=np.clip((t-.35)/(B-.04-.35),0,1); gate=(t<B-.04)*1.; suck=np.zeros(N)
for lo,hi,p in ((90,300,2.2),(300,900,3.2),(900,2600,5)): suck+=bp(n(),lo,hi)*s**p*gate
suck+=.4*np.sin(2*np.pi*np.cumsum(45+75*s**3)/SR)*s**2.5*gate
def bang(k,f0,f1,dec):
    ph=2*np.pi*np.cumsum(f1+(f0-f1)*np.exp(-c*k))/SR
    body=np.tanh(3.2*np.sin(ph)*np.exp(-c*dec))                    # grave saturado: se oye también en altavoz de teléfono
    crack=lp(n(),3800,3)*np.exp(-c*55)*1.7                          # golpe seco de presión
    air=bp(n(),120,900)*np.exp(-c*9)*1.5
    low=lp(n(),160,3)*np.exp(-c*3.2)*4
    mid=bp(np.tanh(6*np.sin(ph)*np.exp(-c*dec))+.0,150,900)*2.2   # armónicos: el cuerpo que sí reproduce un teléfono
    return body*.8+crack*1.5+air*1.7+low*.6+mid
b=at(bang(16,170,38,3.4),B)+.62*at(bang(18,140,42,4.2),B+.105)      # el doble golpe del boom sónico
# desgarro grave que acompaña a la grieta
tear=bp(n(),180,1500)*np.repeat(r.random(N//240+1)**3,240)[:N]*np.exp(-np.maximum(0,t-B)*5)*(t>B)*1.6
# retumbo largo que rebota
ir=lp(r.standard_normal(int(SR*2.6)),520,2)*np.exp(-np.arange(int(SR*2.6))/SR*2.1); ir/=np.sqrt((ir**2).sum())
rum=fftconvolve(b,ir)[:N]*.55
# la marca se condensa: soplo grave y golpe blando
w=np.clip(1-np.abs(t-2.72)/.55,0,1)**2; whoosh=bp(n(),110,700)*w*.8
th=at(np.tanh(2*np.sin(2*np.pi*np.cumsum(44+60*np.exp(-c*20))/SR)*np.exp(-c*6))*.55+lp(n(),500)*np.exp(-c*14)*.8,2.93)
x=.10*amb+.30*suck+b+tear*.9+rum+whoosh*.35+th
x=hp(x,28); x=lp(x,5200,2)
x=np.tanh(x/np.max(np.abs(x))*2.6); x*=np.clip((4.9-t)/.9,0,1)
d=int(.011*SR); L=x; R=.8*x+.2*np.concatenate([np.zeros(d),x])[:N]
y=np.stack([L,R],1); y=y/np.abs(y).max()*.93
with wave.open('boom.wav','wb') as f: f.setnchannels(2); f.setsampwidth(2); f.setframerate(SR); f.writeframes((y*32767).astype('<i2').tobytes())
e=lambda a,b:20*np.log10(np.sqrt((x[int(a*SR):int(b*SR)]**2).mean())+1e-9)
print([round(e(i/4,i/4+.25),1) for i in range(19)])
S=np.abs(np.fft.rfft(x[int(1.25*SR):int(2*SR)]))**2; F=np.fft.rfftfreq(int(2*SR)-int(1.25*SR),1/SR); print({k:round(100*S[(F>=a)&(F<b)].sum()/S.sum(),1) for k,a,b in (('<100',0,100),('100-400',100,400),('400-2k',400,2000),('>2k',2000,24000))})
