# Sonido original de vidrio rompiéndose, sincronizado con la intro (sin muestras de terceros)
import numpy as np, wave, subprocess
sr=44100; T=4.7; N=int(sr*T); rng=np.random.default_rng(7)
out=np.zeros((N,2))
def add(sig,t,pan=0.0,g=1.0):
    i=int(t*sr); n=min(len(sig),N-i)
    if n<=0:return
    a=(pan+1)*np.pi/4
    out[i:i+n,0]+=sig[:n]*g*np.cos(a); out[i:i+n,1]+=sig[:n]*g*np.sin(a)
def hp(x,fc):   # paso alto por FFT
    X=np.fft.rfft(x); f=np.fft.rfftfreq(len(x),1/sr); return np.fft.irfft(X/(1+(fc/np.maximum(f,1))**4),len(x))
def shard(f,d):  # trozo de vidrio: modos inarmónicos con caída rápida
    n=int(sr*d*5); t=np.arange(n)/sr; s=np.zeros(n)
    for r,a in [(1,1),(1.58,.7),(2.32,.55),(2.93,.4),(3.87,.3)]:
        fr=f*r*rng.uniform(.98,1.02)
        if fr<19000: s+=a*np.sin(2*np.pi*fr*t+rng.uniform(0,6.28))*np.exp(-t/(d/r**.6))
    s[:22]*=np.linspace(0,1,22); return s
def burst(d,fc):
    n=int(sr*d*6); t=np.arange(n)/sr; return hp(rng.standard_normal(n),fc)*np.exp(-t/d)
# fisura: chasquidos que se aceleran
for k in range(26):
    t=0.12+0.60*(k/26)**0.75+rng.uniform(0,.012)
    add(burst(rng.uniform(.0015,.004),2500),t,rng.uniform(-.4,.4),.10+.20*k/26)
    if k%3==0: add(shard(rng.uniform(4000,7500),.02),t,rng.uniform(-.5,.5),.04)
# rotura de cada corte (el central primero y más fuerte; tirón y apertura)
for t0,g in [(0.74,1.0),(0.90,.42),(0.94,.42),(1.06,.32),(1.10,.32)]:
    for dt,k in [(0,.55),(0.17,1.0)]:
        add(burst(.010,1200),t0+dt,0,.75*g*k); add(burst(.07,3500),t0+dt,0,.30*g*k)
        n=int(sr*.25); t=np.arange(n)/sr
        add(np.sin(2*np.pi*(70*t+30*np.exp(-t*30)/-30))*np.exp(-t/.05),t0+dt,0,.55*g*k)
        for _ in range(int(34*g*k)+4):
            add(shard(rng.uniform(1800,7000),rng.uniform(.02,.09)),t0+dt+rng.exponential(.05),rng.uniform(-.8,.8),rng.uniform(.03,.11)*(.5+.5*g))
# trocitos que caen
for _ in range(95):
    t=1.05+rng.exponential(.38)
    if t<3.2: add(shard(rng.uniform(3000,9500),rng.uniform(.015,.06)),t,rng.uniform(-.9,.9),.075*np.exp(-(t-1.05)/.7)*rng.uniform(.4,1))
# brillo suave con el destello y con el nombre
for t0,g in [(2.0,.05),(3.25,.05)]:
    for f in (1318,1976,2637,3951): add(shard(f,.45),t0+rng.uniform(0,.06),rng.uniform(-.4,.4),g)
# sala corta
ir=rng.standard_normal((int(sr*.7),2))*np.exp(-np.arange(int(sr*.7))/sr/.16)[:,None]
L=N+len(ir); wet=np.stack([np.fft.irfft(np.fft.rfft(out[:,c],L)*np.fft.rfft(ir[:,c],L),L)[:N] for c in (0,1)],1)
wet*=np.abs(out).max()/np.abs(wet).max(); x=out+.16*wet
x=np.tanh(x/np.abs(x).max()*2.0); x*=.80/np.abs(x).max()
f=int(sr*.35); x[-f:]*=np.linspace(1,0,f)[:,None]
w=wave.open('/home/claude/preview/glass.wav','wb'); w.setnchannels(2); w.setsampwidth(2); w.setframerate(sr); w.writeframes((x*32767).astype('<i2').tobytes()); w.close()
for a in np.arange(0,4.7,.2): print(f"{a:.1f}:{np.sqrt((x[int(a*sr):int((a+.2)*sr)]**2).mean()):.3f}",end=' ')
