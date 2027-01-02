# The music and sounds of an ad with a voice, made here from nothing (no licence needed), and the mix with the voice. Every ad has its own band (BANDS).
# python3 talk-music.py <ad> voice.wav data.json out.wav      (numpy, scipy, soundfile, ffmpeg; about 15 s; data.json: AD=<ad> PAGE=talk.html node render.cjs data)
import sys, json, subprocess, os, numpy as np, soundfile as sf
from scipy.signal import butter, sosfilt, sosfiltfilt, lfilter, fftconvolve
AD, VOICE, DATA, OUT = sys.argv[1:5]; HERE = os.path.dirname(os.path.abspath(__file__))
SR = 48000; VJ = json.load(open(f'{HERE}/talk/{AD}-voice.json')); D = json.load(open(DATA)); T = VJ['length']; N = int(T * SR); S = .15; rng = np.random.default_rng(7)   # 100 bpm, S = one sixteenth
at = VJ['at']; c = D['cuts']
# every ad has the same bars up to 12.0 (the person); the second part starts on the word "hundred" (B2), on a beat. X = how much longer the person's scene is than in the Spanish ad
HUNDRED = {'es': 'cien', 'sq': 'njëqind', 'fr': 'cent', 'tr': 'Yüzde', 'pt': 'cem', 'de': 'Hundert'}[AD]
b2 = next(x[1] for x in VJ['words'] if x[0].strip('¿?¡!.,').lower() == HUNDRED.lower() and x[1] >= at['m'] - .05); B2 = round(b2 / .6) * .6; assert abs(B2 - b2) < .06, (B2, b2); X = round(B2 - 19.8, 3); assert X in (0, 2.4), X
Y = round((at['s'] - 28.35 - X) / .6) * .6; assert abs(at['s'] - 28.35 - X - Y) < .06 and 0 <= Y < 1.3, Y   # seconds more for the name and the button (a voice that needs longer for them)
# ---- the band of every ad: the rhythm, the string that plays the tune, how far the song is moved (half tones from C major / A minor) and its chords
BANDS = {
    'es': dict(beat='dembow', lead='mar', up=0, hook=('Am', 'G'), fly=('F', 'G'), land='C', who=('Am', 'F', 'G'), free=('F', 'G', 'C', 'F', 'G'), v=(55, 59, 62)),
    'sq': dict(beat='dembow', lead='cifteli', up=0, hook=('Am', 'G'), fly=('F', 'E'), land='C', who=('Am', 'Dm', 'C', 'E'), free=('F', 'G', 'Am', 'F', 'E'), v=(52, 56, 59)),
    'tr': dict(beat='darbuka', lead='saz', up=5, hook=('Am', 'G'), fly=('F', 'E'), land='C', who=('Am', 'Dm', 'F', 'E'), free=('F', 'G', 'Am', 'F', 'E'), v=(52, 56, 59)),
    'fr': dict(beat='disco', lead='accordion', up=0, hook=('Am7', 'G7'), fly=('F7', 'G7'), land='C7', who=('Am7', 'F7', 'C7', 'G7'), free=('F7', 'G7', 'Em7', 'F7', 'G7'), v=(55, 59, 62)),
    'pt': dict(beat='samba', lead='cavaquinho', up=-5, hook=('Am7', 'G7'), fly=('F7', 'G7'), land='C7', who=('Am7', 'Dm7', 'G7', 'C7'), free=('F7', 'G7', 'Em7', 'F7', 'G7'), v=(55, 59, 62)),
    'de': dict(beat='house', lead='pluck', up=2, hook=('Am', 'G'), fly=('F', 'G'), land='C', who=('Am', 'F', 'C', 'G'), free=('F', 'G', 'C', 'F', 'G'), v=(55, 59, 62))}
B = BANDS[AD]; RY, LEAD, UP = B['beat'], B['lead'], B['up']
bus = {k: np.zeros((2, N)) for k in ('kick', 'drum', 'bass', 'play', 'fx', 'click', 'wet')}
def put(b, x, t, g=1., pan=0., wet=0.):
    i = int(round(t * SR))
    if i < 0: x = x[..., -i:]; i = 0
    x = x[..., :max(0, N - i)]; n = x.shape[-1]
    if not n: return
    y = np.stack([x * np.cos((pan + 1) * np.pi / 4), x * np.sin((pan + 1) * np.pi / 4)]) * 1.2 if x.ndim == 1 else x
    bus[b][:, i:i + n] += y * g
    if wet: bus['wet'][:, i:i + n] += y * g * wet
tt = lambda d: np.arange(int(d * SR)) / SR
hz = lambda m: 440 * 2 ** ((m - 69) / 12)
def flt(x, lo=0, hi=0, o=2):
    if lo: x = sosfilt(butter(o, lo, 'high', fs=SR, output='sos'), x)
    if hi: x = sosfilt(butter(o, hi, 'low', fs=SR, output='sos'), x)
    return x
noise = lambda d: rng.normal(size=int(d * SR))
fade = lambda x, a=.003, b=.02: x * np.minimum(1, np.arange(x.shape[-1]) / (a * SR)) * np.minimum(1, np.arange(x.shape[-1])[::-1] / (b * SR))
# ---- instruments
def kick(): t = tt(.36); f = 48 + 190 * np.exp(-t * 42); return fade(np.tanh(1.6 * np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 9)) + .30 * flt(noise(.36), 1800, 9000) * np.exp(-t * 260))
def snare(): t = tt(.24); return fade(.9 * flt(noise(.24), 900, 9500) * np.exp(-t * 27) + .7 * np.sin(2 * np.pi * np.cumsum(205 + 120 * np.exp(-t * 60)) / SR) * np.exp(-t * 34), .001)
def rim(): t = tt(.09); return fade((np.sin(2 * np.pi * 1750 * t) + .6 * np.sin(2 * np.pi * 2480 * t)) * np.exp(-t * 90) + .5 * flt(noise(.09), 2500) * np.exp(-t * 140), .0005)
def clap(): t = tt(.28); n = flt(noise(.28), 900, 8000); return n * sum(np.exp(-np.maximum(t - d, 0) * (130 if d < .02 else 20)) * (t >= d) for d in (0, .010, .021)) * .6
def shaker(d=.07): t = tt(d); return flt(noise(d), 6000, 14000) * np.sin(np.pi * np.minimum(1, t / d)) ** 2
def conga(m, d=.3): t = tt(d); return fade(np.sin(2 * np.pi * np.cumsum(hz(m) * (1 + .25 * np.exp(-t * 70))) / SR) * np.exp(-t * 15) + .25 * flt(noise(d), 1200, 6000) * np.exp(-t * 180), .001)
def dum(): t = tt(.42); return fade(np.sin(2 * np.pi * np.cumsum(92 + 70 * np.exp(-t * 55)) / SR) * np.exp(-t * 9.5) + .18 * flt(noise(.42), 500, 3500) * np.exp(-t * 150), .001)                                   # the darbuka: the middle of the skin,
def tek(f=880, d=.16): t = tt(d); return fade((np.sin(2 * np.pi * f * t) + .55 * np.sin(2 * np.pi * f * 1.93 * t) + .3 * np.sin(2 * np.pi * f * 2.9 * t)) * np.exp(-t * 46) + .55 * flt(noise(d), 2600, 10000) * np.exp(-t * 75), .0005)   # and its edge
def surdo(): t = tt(.6); return fade(np.sin(2 * np.pi * np.cumsum(66 + 22 * np.exp(-t * 30)) / SR) * np.exp(-t * 5.6) + .12 * flt(noise(.6), 200, 1200) * np.exp(-t * 60), .002, .05)
def tamborim(): t = tt(.08); return fade(np.sin(2 * np.pi * 1060 * t) * np.exp(-t * 85) + .7 * flt(noise(.08), 2200, 11000) * np.exp(-t * 120), .0004)
def agogo(f): t = tt(.28); return fade((np.sin(2 * np.pi * f * t) + .6 * np.sin(2 * np.pi * f * 2.71 * t) + .25 * np.sin(2 * np.pi * f * 4.2 * t)) * np.exp(-t * 20), .0006)
def bass(m, d): t = tt(d); f = hz(m) * (1 + .5 * np.exp(-t * 60)); p = 2 * np.pi * np.cumsum(f) / SR; x = np.sin(p) + .32 * np.sin(2 * p) + .16 * np.sin(3 * p); return fade(np.tanh(1.9 * x * (np.exp(-t * 2.2))) * .8, .004, .03)
_g = {}
def nylon(m, d=.8, damp=.5, hard=3800, k=0):   # a plucked string (Karplus-Strong)
    if (m, d, damp, hard, k) in _g: return _g[m, d, damp, hard, k]
    P = SR / hz(m) * (1 + (.0011 if k else -.0009)); n0 = int(P - .8); a = P - n0 - .5; h = np.convolve([.5, .5], [1 - a, a]) if a < 1 else np.convolve([.5, .5], [0, 2 - a, a - 1]); r = np.random.default_rng(m * 7 + k)
    e = np.zeros(int(d * SR)); L = int(P); b = r.uniform(-1, 1, L); b = sosfiltfilt(butter(2, hard, 'low', fs=SR, output='sos'), np.tile(b, 3))[L:2 * L]; b -= b.mean(); e[:L] = b; c = max(1, int(.17 * P)); e[c:] -= .8 * e[:-c]
    den = np.zeros(n0 + len(h)); den[0] = 1; den[n0:] = -h * .9985; y = lfilter([1], den, e); t = tt(d)[:len(y)]
    y = y * np.exp(-t * (1 - damp) * 9); y = y + .5 * sosfilt(butter(2, [90, 260], 'band', fs=SR, output='sos'), y); y = fade(y, .0005, .05); _g[m, d, damp, hard, k] = y / (np.abs(y).max() + 1e-9); return _g[m, d, damp, hard, k]
def strum(t, ns, g, d=.45, damp=.45, up=False, hard=3600):
    for i, n in enumerate(ns[::-1] if up else ns):
        for k in (0, 1): put('play', nylon(n, d, damp, hard, k), t + i * .009 + k * .004 + rng.uniform(0, .004), g * (.8 if up else 1) * rng.uniform(.85, 1.05), -.55 if k else .55, .22)
def saws(f, d, cut, det=(-.13, -.06, 0, .07, .12), env=0):   # f = pitch or glide (array)
    t = tt(d); x = 0
    for c in det:
        ff = (f if np.ndim(f) else np.full(len(t), f)) * 2 ** (c / 12); ph = np.cumsum(ff) / SR + rng.random(); s = 2 * (ph % 1) - 1; dt = ff / SR; u = ph % 1   # saw with soft corners
        s -= np.where(u < dt, 2 * u / dt - (u / dt) ** 2 - 1, 0) + np.where(u > 1 - dt, ((u - 1) / dt) ** 2 + 2 * (u - 1) / dt + 1, 0); x = x + s
    return flt(x / len(det), 0, cut, 4)
def stab(ns, d=.5, cut=5200, g=1): t = tt(d); x = sum(saws(hz(n), d, cut) for n in ns) / len(ns) ** .7; return fade(x * (np.exp(-t * 5.5) + .12 * np.exp(-t * 1.5)) * g, .002, .05)
def reed(m, d): return fade(saws(hz(m), d, 3600, (-.13, 0, .14)) + .55 * saws(hz(m - 12), d, 2600, (-.05, .05)), .028, .07)   # an accordion: three reeds, a little out of tune with each other
def mar(m, d=.9): t = tt(d); f = hz(m); return fade(np.sin(2 * np.pi * f * t) * np.exp(-t * 6.5) + .32 * np.sin(2 * np.pi * f * 3.93 * t) * np.exp(-t * 26) + .10 * np.sin(2 * np.pi * f * 9.2 * t) * np.exp(-t * 70), .001)
def bell(m, d=1.4): t = tt(d); f = hz(m); return fade(np.sin(2 * np.pi * f * t + 1.3 * np.exp(-t * 7) * np.sin(2 * np.pi * f * 3.5 * t)) * np.exp(-t * 3.6) + .25 * np.sin(4 * np.pi * f * t) * np.exp(-t * 6), .002)
def swell(d, lo, hi, up=True, p=1.7):   # wind: a band of noise that wanders
    t = tt(d); u = t / d; x = np.zeros(len(t)); n = noise(d); B = 12
    for i in range(B): v = i / (B - 1); c = lo * (hi / lo) ** v; x += sosfilt(butter(1, [c * .7, min(c * 1.4, 20000)], 'band', fs=SR, output='sos'), n) * np.exp(-((u if up else 1 - u) - v) ** 2 * 22)
    return fade(x * (u ** p if up else np.sin(np.pi * np.minimum(1, u ** .7)) ** 1.3), .004, .01)
def boom(d=1.6, f0=36): t = tt(d); return fade(np.tanh(1.5 * np.sin(2 * np.pi * np.cumsum(f0 + 75 * np.exp(-t * 10)) / SR) * np.exp(-t * 2.9)) + .35 * flt(noise(d), 70, 2400) * np.exp(-t * 6), .001, .1)
def crash(d=1.8): t = tt(d); return fade(flt(noise(d), 3500, 15000) * np.exp(-t * 3.0), .001, .2)
K, SN, RI, CL, HA = kick(), snare(), rim(), clap(), flt(noise(.05), 8000, 16000) * np.exp(-tt(.05) * 70)
HO, DU, TE, KA, SU, TA = flt(noise(.17), 7000, 15000) * np.exp(-tt(.17) * 19), dum(), tek(), tek(1010, .1), surdo(), tamborim()
# ---- the song: chords, first note of the bass, strings of the guitar
CH = {'Am': (33, [57, 64, 69, 72]), 'G': (31, [55, 62, 67, 71]), 'F': (29, [53, 60, 65, 69]), 'C': (36, [55, 60, 64, 72]), 'E': (28, [52, 59, 64, 68]), 'Dm': (26, [57, 62, 65, 69]),
      'Am7': (33, [55, 60, 64, 69]), 'G7': (31, [53, 59, 62, 69]), 'F7': (29, [53, 57, 60, 64]), 'C7': (36, [52, 59, 62, 67]), 'Em7': (28, [55, 59, 62, 64]), 'Dm7': (26, [53, 57, 60, 65])}   # the sevenths of F and C are the soft ones (major)
CH = {k: ((r + UP) + (12 if r + UP < 28 else 0), [n + UP for n in ns]) for k, (r, ns) in CH.items()}; up = lambda *m: [n + UP for n in m]
DARB = {0: (DU, .62), 2: (TE, .34), 3: (KA, .13), 5: (KA, .12), 6: (TE, .36), 7: (KA, .14), 8: (DU, .60), 10: (KA, .18), 11: (KA, .13), 12: (TE, .38), 14: (KA, .17), 15: (KA, .15)}
duck = np.ones(N)
def drum(t, b, v, top, soft):   # one sixteenth of the drums, b = its place in the bar
    if b % 4 == 0: put('kick', K, t, v * {'samba': .62, 'darbuka': .74}.get(RY, .92)); j = int(t * SR); q = tt(.28); m = min(len(q), N - j); duck[j:j + m] = np.minimum(duck[j:j + m], 1 - .55 * v * np.exp(-q[:m] * 13))
    if top and b % 8 == 4: put('drum', CL, t, .26 * top, 0, .25)
    put('drum', shaker(), t + (.012 if b % 2 else 0), (.20 if b % 4 == 2 else .11) * (.6 + .4 * v), .45)
    if top and b % 4 == 2 and RY in ('dembow', 'darbuka'): put('drum', HA, t, .20 * top, -.35)
    if RY == 'dembow':
        if b in (3, 6, 11, 14): put('drum', RI if soft else SN, t, (.50 if b in (6, 14) else .42) * v * (.8 if soft else 1), .08, .10); soft or put('drum', RI, t, .22 * v, -.25)
        if b in (2, 7, 10, 13): put('drum', conga(62 if b in (2, 10) else 57), t, .17 * v, -.5, .15)
    elif RY == 'darbuka':
        if b in DARB: x, g = DARB[b]; put('drum', x, t, g * v * (.85 if soft else 1) * rng.uniform(.9, 1.05), -.12 if x is DU else .22, .12)
    elif RY == 'samba':
        if b in (4, 12): put('drum', SU, t, .74 * v, -.1, .05)
        if b in (3, 7, 11, 15): put('kick', K, t, .24 * v)
        if b in (0, 2, 4, 5, 7, 9, 11, 12, 14): put('drum', TA, t + rng.uniform(0, .004), (.24 if soft else .32) * v * (1 if b in (0, 5, 7, 12) else .75), .38, .12)
        put('drum', HA, t, (.19 if b % 4 in (0, 3) else .08) * v, -.4)
        if not soft and top and b in (0, 2, 5, 7, 10, 12, 14): put('drum', agogo(1180 if b in (0, 2, 10) else 890), t, .060 * v, -.55, .2)
    else:   # disco, house: the kick on every beat, the open hat between them
        if b % 4 == 2: put('drum', HO, t, (.20 if soft else .30) * v, -.25, .05)
        if b in (4, 12): put('drum', RI if soft else CL, t, (.34 if soft else .30) * v, .1, .2)
        if b in (7, 10, 15) and not soft: put('drum', conga(64 if b == 10 else 60), t, .13 * v, -.5, .15)
LOW = {'dembow': ((0, 3, 6, 8, 11, 14), (0, 0, 7, 0, 0, 12)), 'darbuka': ((0, 4, 6, 8, 11, 14), (0, 0, 12, 0, 7, 12)), 'disco': ((0, 2, 4, 6, 8, 10, 12, 14), (0, 12, 0, 12, 0, 12, 7, 12)), 'samba': ((0, 3, 4, 7, 8, 11, 12, 15), (0, 7, 7, 0, 0, 7, 7, 0)), 'house': ((0, 3, 6, 10, 12, 14), (0, 0, 0, 12, 7, 0))}[RY]
def chords(t, b, ns, g, soft):   # what the strings (or keys) play under the tune
    hit = lambda a: b in a
    if LEAD in ('mar', 'cifteli', 'pluck', 'accordion'):
        if hit((0, 3, 6, 8, 11, 14)): a = (1, .62, .85, .72, .62, .85)[(0, 3, 6, 8, 11, 14).index(b)]; strum(t, ns if b % 8 == 0 else ns[1:], (.15 if LEAD in ('mar', 'cifteli') else .10) * a * g, up=b in (3, 11))
        if hit((2, 5, 10, 13)): n = ns[(3, 2, 3, 1)[(2, 5, 10, 13).index(b)]] + 12; put('play', nylon(n, .5, .5, 5000), t, .10 * g, .3 if b % 2 else -.3, .4)
    if LEAD == 'pluck' and hit((0, 3, 6, 8, 11, 14)): n = ns[(0, 2, 3, 1, 2, 3)[(0, 3, 6, 8, 11, 14).index(b)]] + 12; put('play', mar(n, .6), t, .13 * g, .35 if b % 2 else -.35, .35); soft or put('play', stab(ns[1:], .24, 3200), t, .075 * g, 0, .25)
    if LEAD == 'accordion' and hit((0, 3, 6, 10, 12)): put('play', stab(ns, .26, 2300), t, (.10 if soft else .16) * g, .15, .25)
    if LEAD == 'saz' and hit((0, 2, 3, 4, 6, 8, 10, 11, 12, 14)):   # the saz keeps one string ringing under the chord
        a = 1 if b % 4 == 0 else .6; strum(t, [ns[0], ns[1], ns[0] + 12], .125 * a * g, .4, .5, b in (3, 11), 6500)
        if hit((0, 8)): strum(t, ns[1:], .07 * g, .9, .6)
    if LEAD == 'cavaquinho' and hit((0, 3, 5, 7, 10, 12, 15)): strum(t, [n + 12 for n in ns], .105 * (1 if b in (0, 5, 10) else .7) * g, .26, .25, b in (3, 7, 15), 6500)
    if LEAD == 'cavaquinho' and hit((0, 6, 8, 14)): strum(t, ns, .085 * g, .6, .5)
def beat(t0, name, n=16, drums=1., low=1., gtr=1., pad=0., top=0., soft=False):
    root, ns = CH[name]; d = n * S
    for s in range(n):
        t, b = t0 + s * S, s % 16
        if drums: drum(t, b, drums, top, soft)
        if low and b in LOW[0]: i = LOW[0].index(b); nx = (LOW[0] + (16,))[i + 1] - b; put('bass', bass(root + LOW[1][i], .15 * nx * (.80 if RY == 'disco' else .96)), t, (.55 if RY != 'samba' or b % 4 == 0 else .36) * low)
        if gtr: chords(t, b, ns, gtr, soft)
    if pad: p = sum(saws(hz(x), d + .15, 2400 if pad > .6 else 1300) for x in ns) / 3; put('play', fade(p, .03, .16), t0, .16 * pad, 0, .35)
h1, h2 = B['hook']; f1, f2 = B['fly']; W = B['who']; R = B['free']
beat(0, h1, pad=.35); beat(2.4, h2, 12, pad=.35); beat(4.2, h2, 4, drums=0, low=0, gtr=.7)       # hook, button
beat(4.8, f1, top=1, pad=.9); beat(7.2, f2, 4, top=1, pad=.9); beat(7.8, f2, 8, drums=.0, low=0, gtr=.0, pad=.5); beat(9.0, f2, 4, drums=.6, low=.6, gtr=.8)   # in the air, surprise
beat(9.6, B['land'], top=.8, pad=.9)   # the landing
for i in range(2 + round(X / 2.4)): beat(12.0 + 2.4 * i, W[i], drums=.72, low=.8, gtr=1.1, pad=.45 if i else .4, soft=True)   # the person
beat(16.8 + X, W[2 + round(X / 2.4)], 8, drums=.72, low=.8, gtr=1.1, pad=.45, soft=True)
# ---- the tune (only where the voice leaves room it is loud, see the ducking below): [sixteenth, note] of every bar
TUNE = {
    'mar': ([(0, 77), (3, 81), (5, 84), (6, 84), (8, 79), (11, 81), (14, 84)], [(0, 84), (3, 83), (6, 79), (8, 76), (11, 79), (13, 84)],
            [(0, 84), (3, 81), (6, 77), (8, 81), (11, 84), (14, 86)], [(0, 86), (3, 83), (6, 79), (8, 83), (11, 86), (14, 88)], [(0, 88), (3, 84), (6, 79), (8, 84), (11, 88), (14, 91)], [(0, 89), (3, 88), (6, 84)]),
    'cifteli': ([(0, 81), (1, 83), (2, 84), (4, 84), (5, 83), (6, 81), (8, 77), (9, 79), (10, 81), (12, 81), (13, 79), (14, 77)], [(0, 84), (1, 83), (2, 84), (4, 88), (6, 86), (7, 84), (8, 83), (9, 84), (10, 86), (12, 84), (14, 79)],
                [(0, 84), (1, 86), (2, 84), (3, 83), (4, 81), (6, 84), (8, 81), (9, 83), (10, 84), (12, 86), (14, 84)], [(0, 86), (1, 88), (2, 86), (3, 84), (4, 83), (6, 86), (8, 83), (9, 84), (10, 86), (12, 88), (14, 86)], [(0, 88), (1, 89), (2, 88), (3, 86), (4, 84), (6, 88), (8, 84), (9, 86), (10, 88), (12, 89), (14, 88)], [(0, 89), (2, 88), (4, 86), (6, 84)]),
    'saz': ([(0, 77), (2, 81), (3, 83), (4, 84), (6, 83), (7, 81), (8, 84), (10, 83), (11, 81), (12, 79), (14, 81)], [(0, 79), (2, 83), (3, 84), (4, 86), (6, 84), (7, 83), (8, 84), (10, 79), (12, 84), (14, 88)],
            [(0, 84), (2, 84), (3, 86), (4, 84), (5, 83), (6, 81), (8, 84), (10, 83), (11, 81), (12, 83), (14, 84)], [(0, 86), (2, 86), (3, 88), (4, 86), (5, 84), (6, 83), (8, 86), (10, 84), (11, 83), (12, 84), (14, 86)], [(0, 88), (2, 88), (3, 89), (4, 88), (5, 86), (6, 84), (8, 88), (10, 86), (11, 84), (12, 86), (14, 88)], [(0, 89), (2, 88), (4, 84)]),
    'accordion': ([(0, 84), (3, 81), (6, 79), (8, 77), (12, 76), (14, 77)], [(0, 79), (3, 84), (6, 88), (8, 86), (12, 84)],
                  [(0, 84), (3, 88), (6, 89), (8, 88), (12, 84)], [(0, 86), (3, 89), (6, 91), (8, 89), (12, 86)], [(0, 88), (3, 91), (6, 93), (8, 91), (12, 88)], [(0, 93), (3, 91), (6, 89)]),
    'cavaquinho': ([(0, 81), (3, 84), (5, 84), (7, 83), (10, 81), (12, 79), (15, 81)], [(0, 79), (3, 83), (5, 84), (7, 88), (10, 86), (12, 84), (15, 83)],
                   [(0, 84), (3, 84), (5, 81), (7, 84), (10, 88), (12, 86), (15, 84)], [(0, 86), (3, 86), (5, 83), (7, 86), (10, 89), (12, 88), (15, 86)], [(0, 88), (3, 88), (5, 84), (7, 88), (10, 91), (12, 89), (15, 88)], [(0, 93), (3, 91), (5, 89), (7, 88)]),
    'pluck': ([(0, 84), (3, 81), (6, 84), (8, 88), (10, 86), (12, 84), (14, 81)], [(0, 88), (3, 84), (6, 79), (8, 84), (10, 86), (12, 88), (14, 84)],
              [(0, 84), (2, 88), (5, 84), (8, 81), (10, 84), (13, 88)], [(0, 86), (2, 91), (5, 86), (8, 83), (10, 86), (13, 91)], [(0, 88), (2, 91), (5, 88), (8, 84), (10, 88), (13, 91)], [(0, 93), (2, 91), (5, 88)])}[LEAD]
def tune(t0, seq, g=.16, end=16):
    for i, (s, m) in enumerate(seq):
        t, m, nx = t0 + s * S, m + UP, (seq[i + 1][0] if i + 1 < len(seq) else end) - s
        if LEAD in ('mar', 'pluck'): put('play', mar(m), t, g, .25 * np.sin(s), .45); put('play', stab([m], .22, 4200), t, g * (.35 if LEAD == 'mar' else .55), -.25 * np.sin(s), .35)
        elif LEAD == 'accordion': put('play', reed(m, .15 * nx * .94), t, g * .62, .12, .35); put('play', mar(m), t, g * .30, -.2, .4)
        elif LEAD == 'cavaquinho':
            for k in (0, 1): put('play', nylon(m, .5, .45, 7000, k), t + .003 * k, g * 1.15, -.3 if k else .3, .35)
            put('play', mar(m), t, g * .32, 0, .4)
        else:   # two strings struck together: the tune and the one that always rings (cifteli: struck again and again; saz: with its octave)
            n = nx if LEAD == 'cifteli' and nx < 3 else 1
            for r in range(n):
                for k in (0, 1): put('play', nylon(m, .62 if LEAD == 'saz' else .42, .58 if LEAD == 'saz' else .40, 8200, k), t + r * S + .004 * k, g * (1.25 if not r else .7), -.28 if k else .28, .35)
                put('play', nylon(m - 12 if LEAD == 'saz' else 64 + UP, .42, .45, 6000), t + r * S + .006, g * (.55 if not r else .35), 0, .2)
            put('play', mar(m), t, g * .22, 0, .4)
tune(4.8, TUNE[0]); tune(9.6, TUNE[1])
def tape(t0, d, end):   # the tape stops: everything of the band slows down, then silence
    a, b, e = int(t0 * SR), int((t0 + d) * SR), int(end * SR); u = np.arange(b - a) / (b - a); pos = a + np.cumsum((1 - u) ** 1.25)
    for k in ('kick', 'drum', 'bass', 'play', 'wet'): x = bus[k]; x[:, a:b] = [np.interp(pos, np.arange(N), c) * (1 - u) ** .35 for c in x]; x[:, b:e] = 0
tape(16.95 + X, .42, N / SR)
# the second part starts on the word "hundred"
for i in range(3): beat(B2 + 2.4 * i, R[i], top=1, pad=1); tune(B2 + 2.4 * i, TUNE[2 + i], .17)
beat(B2 + 7.2, R[3], 8 + round(Y / S), top=1, pad=1); beat(B2 + 8.4 + Y, R[4], 10, drums=0, low=0, gtr=.9, pad=.5); tune(B2 + 7.2, TUNE[5], .17, 8)
# ---- sounds of the picture (v = the chord that waits: G, or E in the minor songs)
v0, v1, v2 = B['v']; tap = at['c'] + .46
put('fx', boom(1.2), 0, .55, 0, .15); put('fx', crash(1.0), 0, .10, 0, .2)
def jetpass(d, peak, g, t):   # engine that comes and goes: roar + whine with the falling pitch of something that passes
    q = tt(d); u = (q - peak) / .28; e = 1 / (1 + u * u); r = flt(noise(d), 90, 1500) + .35 * flt(noise(d), 1500, 6000); f = 1500 * (1 - .22 * np.tanh(u * 1.1)); w = sum(np.sin(2 * np.pi * np.cumsum(f * k) / SR) * a for k, a in ((1, .5), (1.505, .3), (2.01, .2))); x = (r * .8 + w * .10) * e; pan = np.clip(-.5 + 1.5 * q / d, -1, 1)
    put('fx', fade(np.stack([x * np.cos((pan + 1) * np.pi / 4), x * np.sin((pan + 1) * np.pi / 4)]), .01, .15), t, g, 0, .2)
jetpass(1.0, .30, .40, 0); jetpass(1.7, .85, .55, 1.7)
t = tt(.1); put('fx', fade(np.sin(2 * np.pi * np.cumsum(820 - 380 * t / .1) / SR) * np.exp(-t * 46) + .5 * flt(noise(.1), 2200, 9000) * np.exp(-t * 170), .0005), tap, .75, 0, .2); put('fx', mar(84 + UP, .8), tap + .05, .22, .2, .6); put('fx', mar(91 + UP, .8), tap + .14, .18, -.2, .6)   # the finger on FLY
put('fx', swell(1.0, 250, 9000), 4.76 - 1.0, .50, 0, .25); put('fx', swell(.8, 300, 6000, False), 5.10, .42, .1, .3); put('fx', boom(1.5), 4.8, .62, 0, .2); put('fx', crash(), 4.8, .17, 0, .3)   # into the phone, take-off
put('fx', swell(.45, 400, 8000), c[3] - .42, .40); put('fx', stab(up(v0, v2, v0 + 12, v1 + 12, v2 + 12), .9, 6500), at['g'], .36, 0, .5); put('fx', boom(1.2, 41), at['g'], .55, 0, .2)   # surprise
for i, m in enumerate(up(v0 + 24, v1 + 24, v2 + 24, v0 + 36, v1 + 36)): put('fx', bell(m, .9), at['g'] + .30 + i * .075, .085, -.6 + .3 * i, .8)
put('fx', swell(.55, 300, 7000, False), c[4] - .26, .34, .2, .3); put('fx', bell(79 + UP, 1.3), c[4] - .20, .17, -.15, .7); put('fx', bell(76 + UP, 1.5), c[4] + .02, .17, .15, .7); put('fx', crash(1.6), 9.6, .11, 0, .4); put('fx', boom(1.3), 9.6, .40, 0, .2)   # the landing: the chime of an airport
put('fx', swell(.5, 400, 8000, False), c[5] - .16, .40, -.2, .3)
def pop(t, hi, g=.42): q = tt(.13); f = 520 + 620 * (q / .13) if hi else 900 - 330 * (q / .13); put('fx', fade(np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-q * 30), .001), t, g, .35 if hi else -.35, .3)
for a, mine in D['chat']: pop(a, mine)
if 'i2' in at: pop(at['i2'], 1, .36); [put('fx', bell(m + UP, 1.1), at['i2'] + .05 + i * .07, .10, -.3 + .2 * i, .7) for i, m in enumerate((79, 84, 88))]   # one of ours!
for i, (m, g) in enumerate(((79, .30), (84, .30), (88, .22))): put('fx', mar(m + UP), D['friend'] + i * .12, g, (-.1, .1, .2)[i], .6)
q = tt(1.35); put('fx', fade(np.sin(2 * np.pi * 55 * q) * .5 + .35 * np.sin(2 * np.pi * 82.4 * q), .3, .05), 17.3 + X, .16)   # silence, only the board and a low tone
put('fx', stab(up(48, 60, 64, 67, 72), .9, 6000), at['l'], .46, 0, .5); put('fx', boom(1.2, 41), at['l'], .60, 0, .2); put('fx', bell(84 + UP, 1.4), at['l'] + .02, .24, 0, .8); put('fx', bell(91 + UP, 1.4), at['l'] + .09, .16, .3, .8)   # nothing!
put('fx', swell(.85, 300, 10000), B2 - .86, .60, 0, .2)
for i in range(6): put('drum', SN, B2 - .6 + i * .1, .10 + .05 * i, 0, .1)
put('fx', boom(1.8), B2, .80, 0, .25); put('fx', crash(2.2), B2, .15, 0, .35); put('fx', stab(up(41, 53, 60, 65, 69, 72), 1.0, 5000), B2, .22, 0, .4)
for w, m in ((at['n'], 84), (at['o'], 86), (at['p'], 91)): put('fx', mar(m + UP), w - .01, .20, 0, .5); put('fx', mar(m + 7 + UP), w + .07, .15, .2, .5); put('drum', CL, w, .16, 0, .3)   # three ticks
put('fx', swell(.7, 300, 9000), c[7] - .68, .42, 0, .2); put('fx', boom(1.6), c[7], .62, 0, .2); put('fx', crash(2.0), c[7], .20, 0, .35)   # the name
for i, m in enumerate(up(72, 76, 79, 84, 88)): put('fx', bell(m, 1.2), c[7] + .04 + i * .06, .085, -.5 + .25 * i, .8)
E = 30.0 + X + Y; pop(at['r'] + .12, 1, .34); put('fx', swell(1.45, 250, 7000), E - 1.45, .26, 0, .25)
put('kick', K, E, .9); put('fx', boom(1.0), E, .62, 0, .2); put('fx', stab(up(v0 - 12, v0, v2, v0 + 12, v1 + 12), .9, 5200), E, .26, 0, .4); put('fx', crash(1.0), E, .12, 0, .2)   # open chord, the picture starts again from here
for i, m in enumerate(up(v0 + 24, v1 + 24, v2 + 24, v0 + 36)): put('fx', bell(m, .9), E + i * .07, .11, -.4 + .27 * i, .5)
def clack(lock):   # one leaf of the board
    d = .035; t = tt(d); f = rng.uniform(1500, 2600); x = flt(noise(d), 1400, 9000) * np.exp(-t * 260) + .5 * np.sin(2 * np.pi * f * t) * np.exp(-t * 210) + .55 * np.sin(2 * np.pi * rng.uniform(210, 330) * t) * np.exp(-t * 130); return fade(x, .0003, .004) * (1.5 if lock else 1)
quiet = lambda t: 17.2 + X < t < 18.58 + X
for t, lock in D['flips']: put('click', clack(lock), t + .03, (.34 if quiet(t) else .22) * rng.uniform(.7, 1.1), rng.uniform(-.45, .45), .12)
# ---- mix: the band gives way to the kick and to the voice
v, sr = sf.read(VOICE); assert sr == SR; v = v if v.ndim == 1 else v.mean(1); v = np.pad(v, (0, max(0, N - len(v))))[:N]
env = sosfiltfilt(butter(1, 5, 'low', fs=SR, output='sos'), np.abs(v)); env = np.clip(env / (np.percentile(env[env > .01], 60)), 0, 1)
a1, a2 = np.exp(-1 / (.02 * SR / 48)), np.exp(-1 / (.22 * SR / 48)); e = env[::48]; y = np.zeros(len(e)); z = 0
for i in range(len(e)): k = a1 if e[i] > z else a2; z = k * z + (1 - k) * e[i]; y[i] = z
talk = np.interp(np.arange(N), np.arange(len(y)) * 48 - int(.07 * SR), y)   # 70 ms ahead: the band steps back before the word begins
def under(x, low, mid, high):   # dB taken away while somebody speaks, in three bands
    lo = sosfiltfilt(butter(2, 220, 'low', fs=SR, output='sos'), x); hi = sosfiltfilt(butter(2, 6500, 'high', fs=SR, output='sos'), x); md = x - lo - hi; f = lambda db: 10 ** (-db * talk / 20); return lo * f(low) + md * f(mid) + hi * f(high)
def verb(x, s, d=1.7, k=4.2):
    r = np.random.default_rng(s); q = tt(d); ir = flt(r.normal(size=len(q)), 280, 6500) * np.exp(-q * k); ir /= np.sqrt((ir ** 2).sum()); return fftconvolve(x, ir)[:N]
wet = np.stack([verb(bus['wet'][0], 1), verb(bus['wet'][1], 2)])
stems = {'kick': under(bus['kick'] * .54, 1.5, 3, 3), 'drum': under(bus['drum'] * .82, 2, 4, 3), 'bass': under(bus['bass'] * duck * .43, 2, 5, 3), 'play': under(bus['play'] * (.35 + .65 * duck) * 1.35, 3, 7, 4), 'fx': under(bus['fx'] * .55, 2.5, 10, 7), 'click': under(bus['click'] * .60, 0, 4, 2), 'wet': under(wet * .50, 4, 8, 5)}
band = sum(stems.values())
room = np.stack([verb(v, 5, .35, 16), verb(v, 6, .35, 16)]) * .05
def lufs(x):
    sf.write(OUT + '.t.wav', x.T.astype('float32'), SR, subtype='FLOAT'); r = subprocess.run(['ffmpeg', '-hide_banner', '-nostats', '-i', OUT + '.t.wav', '-af', 'ebur128=peak=true', '-f', 'null', '-'], capture_output=True, text=True).stderr; os.remove(OUT + '.t.wav'); k = r[r.rindex('Summary'):]; return float(k.split('I:')[1].split()[0]), float(k.split('Peak:')[1].split()[0])
vo = np.stack([v, v]) * .7071 * 10 ** (1.5 / 20); lv, lb = lufs(vo)[0], lufs(band)[0]; band *= 10 ** ((lv - 5.5 - lb) / 20); mixd = vo + room + band
f = np.ones(N); k = int(.28 * SR); f[-k:] = np.linspace(1, 0, k) ** 1.3; mixd *= f
g = -14 - lufs(mixd)[0]
def press(db): sf.write(OUT + '.m.wav', (mixd * 10 ** (db / 20)).T.astype('float32'), SR, subtype='FLOAT'); subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', OUT + '.m.wav', '-af', 'acompressor=threshold=-15dB:ratio=1.7:attack=14:release=130:makeup=1,aresample=192000,alimiter=limit=.84:attack=2:release=70:level=false,aresample=48000', '-ar', str(SR), '-c:a', 'pcm_s24le', OUT], check=True); os.remove(OUT + '.m.wav'); return lufs(sf.read(OUT)[0].T)[0]
for _ in range(3): g += -13.6 - press(g)   # loudness for TikTok
press(g); x, _ = sf.read(OUT); print(AD, 'voice', lv, 'band', round(lv - 5.5, 1), 'mix', lufs(x.T))
if len(sys.argv) > 5: [sf.write(f'{sys.argv[5]}-{k}.wav', s.T.astype('float32'), SR) for k, s in {**stems, 'band': band * 10 ** (g / 20), 'vo': (vo + room) * 10 ** (g / 20)}.items()]
