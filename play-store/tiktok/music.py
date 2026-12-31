# The music and sounds of the ad, made here from nothing (no licence needed). python3 music.py out.wav
import sys, wave, numpy as np
SR=48000; T=22; N=SR*T; rng=np.random.default_rng(4)
L=np.zeros(N); R=np.zeros(N); wetL=np.zeros(N); wetR=np.zeros(N); duck=np.ones(N)
def put(x,t,g=1,pan=0,wet=0):
    i=int(t*SR); x=x[:max(0,N-i)]; n=len(x); a,b=g*np.cos((pan+1)*np.pi/4)*1.414,g*np.sin((pan+1)*np.pi/4)*1.414
    L[i:i+n]+=x*a; R[i:i+n]+=x*b; wetL[i:i+n]+=x*a*wet; wetR[i:i+n]+=x*b*wet
def tt(d): return np.arange(int(d*SR))/SR
def filt(x,lo=0,hi=24000):
    f=np.fft.rfftfreq(len(x),1/SR); X=np.fft.rfft(x); X*=1/(1+(f/hi)**4)
    if lo: X*=(f/lo)**4/(1+(f/lo)**4)
    return np.fft.irfft(X,len(x))
hz=lambda m:440*2**((m-69)/12)
def saw(f,d,cut,det=(0,.07,-.07,.13,-.13)):
    t=tt(d); x=0
    for c in det:
        ff=f*2**(c/12); ph=rng.random()
        for k in range(1,int(min(40,cut*2.5/ff))+1): x=x+np.sin(2*np.pi*(k*(ff*t+ph)))/k/(1+(k*ff/cut)**4)**.5
    return x/len(det)
def kick():
    t=tt(.42); f=46+150*np.exp(-t*34); return np.sin(2*np.pi*np.cumsum(f)/SR)*np.exp(-t*7.5)+.25*filt(rng.normal(size=len(t)),1500,8000)*np.exp(-t*190)
def clap():
    t=tt(.3); n=filt(rng.normal(size=len(t)),900,7500); e=sum(np.exp(-np.maximum(t-d,0)*(120 if d<.02 else 17))*(t>=d) for d in(0,.011,.022)); return n*e*.55
def hat(d=.05): t=tt(.22); return filt(rng.normal(size=len(t)),7500,16000)*np.exp(-t/d)
def bell(m,d=1.1): t=tt(d); f=hz(m); return (np.sin(2*np.pi*f*t+1.6*np.exp(-t*9)*np.sin(2*np.pi*f*3*t))+.3*np.sin(4*np.pi*f*t)*np.exp(-t*4))*np.exp(-t*5.2)*np.minimum(1,t*400)
CH=[(53,[65,69,72,76]),(55,[67,71,74,79]),(57,[69,72,76,79]),(48,[64,67,72,79])]   # F G Am C, one bar (2 s) each
K,C,H,HO=kick(),clap(),hat(.03),hat(.12)
drop=lambda t:2<=t<10 or 16<=t<20
for bar in range(11):
    t0=bar*2; root,ns=CH[(bar+3)%4]; full=drop(t0); end=bar==10
    p=sum(saw(hz(n),2.1,2600 if full else 900) for n in ns); e=np.minimum(1,tt(2.1)*30)*np.minimum(1,(2.1-tt(2.1))*10)
    if end: e=e*np.exp(-tt(2.1)*1.5)
    put(p*e,t0,.13 if full else .10,0,.4)
    if not end:
        for i in range(16):
            n=ns[[0,2,1,3,2,1,3,2][i%8]]+12; put(bell(n),t0+i*.125,.10 if full else .075,.5*np.sin(i*1.9),.6)
        for i in range(8):
            if full or 10<=t0<16:
                b=saw(hz(root-12),.24,420 if full else 240,(0,)); b=b*np.minimum(1,tt(.24)*200)*np.exp(-tt(.24)*5); put(b,t0+i*.25,.40 if full and i%2 else (.24 if full else .16))
    else: put(bell(72,2),20,.2,0,.9); put(bell(79,2),20.02,.16,.3,.9); put(saw(hz(36),1.9,300,(0,))*np.exp(-tt(1.9)*2),20,.35)
    if full:
        for i in range(4):
            put(K,t0+i*.5,.78); j=int((t0+i*.5)*SR); q=tt(.32); duck[j:j+len(q)]*=1-.6*np.exp(-q*11); put(HO,t0+i*.5+.25,.20,.15)
            if i%2: put(C,t0+i*.5,.42,0,.35)
        for i in range(16): put(H,t0+i*.125,.10 if i%2 else .06,-.3)
    elif 10<=t0<16:
        for i in range(4):
            if i%2: put(filt(C,600,5000),t0+i*.5,.13,0,.4)
        put(K,t0,.38); put(K,t0+1.25,.26)
put(K,20,.8); put(K,0,.5)
L*=duck; R*=duck
def swell(d,lo,hi,up=True):
    t=tt(d); x=np.zeros(len(t)); n=rng.normal(size=len(t)); B=10
    for i in range(B): c=lo*(hi/lo)**(i/(B-1)); x+=filt(n,c*.75,c*1.35)*np.exp(-((t/d-(i/(B-1)))**2)*26)
    return x*(t/d)**1.6 if up else x*np.sin(np.pi*np.minimum(1,t/d))**1.2
def boom(): t=tt(1.5); return np.sin(2*np.pi*np.cumsum(34+60*np.exp(-t*9))/SR)*np.exp(-t*3)+.35*filt(rng.normal(size=len(t)),60,1800)*np.exp(-t*5)
put(swell(1.55,300,9000),.45,.75,0,.3); put(swell(1.0,300,9000),15.0,.6,0,.3); put(swell(.8,400,8000),17.2,.35)
for t,g in((2,.85),(16,.6),(18,.55),(20,.4)): put(boom(),t,g,0,.3)
for t,p in((3.72,-.6),(5.55,.7),(7.7,.5)): put(swell(.62,500,5000,False),t,.7,p,.3)
t=tt(.09); put(np.sin(2*np.pi*np.cumsum(900-420*t/.09)/SR)*np.exp(-t*50),1.5,.6,0,.2); put(filt(rng.normal(size=len(t)),2500,9000)*np.exp(-t*160),1.5,.4)   # tap
for a in(10.5,11.5,12.5,14,15):   # messages
    q=tt(.16); up=a in(10.5,12.5,15); f=(620+520*q/.16) if up else (980-260*q/.16); put(np.sin(2*np.pi*np.cumsum(f)/SR)*np.exp(-q*24)*np.minimum(1,q*600),a,.42,.3 if up else -.3,.35)
put(bell(76,1.2),8.9,.28,-.2,.7); put(bell(83,1.2),9.02,.28,.2,.7)   # landed
def verb(x,s):
    r=np.random.default_rng(s); q=tt(1.9); ir=filt(r.normal(size=len(q)),250,6500)*np.exp(-q*3.6); ir/=np.sqrt((ir**2).sum()); n=len(x)+len(ir); return np.fft.irfft(np.fft.rfft(x,n)*np.fft.rfft(ir,n),n)[:len(x)]
L+=.55*verb(wetL*duck,1); R+=.55*verb(wetR*duck,2)
x=np.stack([L,R]); x/=np.percentile(np.abs(x),99.7); x=np.tanh(x*1.05)*.86
f=np.ones(N); k=int(.9*SR); f[-k:]=np.linspace(1,0,k)**1.5; x*=f
w=wave.open(sys.argv[1],'wb'); w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x.T*32767).astype('<i2').tobytes()); w.close()
