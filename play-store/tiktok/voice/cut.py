# cut.py <take.wav> <plan.json> <out.wav> <times.json>: every sentence of a take on its beat, the sound of a finished voice, and the time of every word for talk.js and talk-music.py   (numpy, scipy, soundfile, ffmpeg)
#   plan.json (made by plan.py): {"speed": 1.06, "length": 33.4, "parts": [{"id": "a", "a": .02, "b": 1.45, "at": .06, "words": [["Esta", 0, .28], …]}, …]}   a, b, words = seconds in the take, at = second in the ad
#       in a part:  "k": 1.1 = another speed, "drop": [[.60, .75]] = silence that is cut out, "db": 2 = louder
#       for the sound:  "eq" = another filter for ffmpeg, "fill": 0 = the voice has no hole at 5 kHz, "ess": -9 = how loud s and sh may be against the speech (dB)
import sys, json, subprocess, tempfile, numpy as np, soundfile as sf
from scipy.signal import butter, sosfiltfilt, welch
SR = 48000; EQ = 'highpass=f=85,equalizer=f=260:t=q:w=1:g=-1.5,equalizer=f=4200:t=q:w=1.1:g=2.2,treble=g=2.5:f=9000'; PRESS = 'acompressor=threshold=-21dB:ratio=2.4:attack=8:release=110:makeup=3,alimiter=limit=.89:level=false'
bp = lambda y, sr, a, b, o=4: sosfiltfilt(butter(o, [a, b], 'band', fs=sr, output='sos'), y)
lp = lambda y, sr, f: sosfiltfilt(butter(1, f, 'low', fs=sr, output='sos'), y)


def fill(x, sr, hole=1, air=1):
    """Some voices have a hole between 4.7 and 6.2 kHz (Qwen3-TTS: as if behind a cloth): it is filled with the harmonics of the band below. All of them end at 12 kHz: a little air is put above 11 kHz."""
    env = lambda y: np.maximum(lp(np.abs(y), sr, 60), 1e-5)
    def dens(y, a, b): f, P = welch(y, sr, nperseg=4096); return 10 * np.log10(P[(f >= a) & (f < b)].mean() + 1e-16)
    y = x.copy()
    if hole: a = bp(x, sr, 2350, 3600); h = bp(a * a / env(a), sr, 4650, 7400, 3); y += h * 10 ** ((dens(x, 3700, 4500) - 7 - dens(h, 4900, 6000)) / 20)
    if air: b = bp(x, sr, 5600, 8000); k = bp(b * b / env(b), sr, 11000, 15500, 3); y += k * 10 ** ((dens(x, 8000, 10000) - 5 - dens(k, 11500, 15000)) / 20)
    return y


def deess(x, sr, top):
    """s, sh, ç never louder than `top` dB under the speech: only the band 4.5 to 11 kHz is turned down, only while it is too loud."""
    b = bp(x, sr, 4500, 11000); e = np.sqrt(np.maximum(lp(b * b, sr, 40), 1e-12)); n = int(.02 * sr); r = np.sqrt((x[:len(x) // n * n].reshape(-1, n) ** 2).mean(1)); ref = np.median(r[r > np.percentile(r, 40)])
    g = np.clip((ref * 10 ** (top / 20) / e) ** .85, .12, 1); return x - b * (1 - lp(g, sr, 60))


def cut(src, plan, outw, outj):
    P = json.load(open(plan)); x, sr = sf.read(src); v = P['speed']; N = int(P['length'] * SR); o = np.zeros(N); W = []; ends = {}; ff = lambda a, b, f: subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', a, '-af', f, '-ar', str(SR), b], check=True)
    with tempfile.TemporaryDirectory() as d:
        for s in P['parts']:
            k = s.get('k', v); gone = lambda t: sum(min(t, b) - a for a, b in s.get('drop', []) if a < t); E = [max(0, s['a'] - .03)] + [t for h in s.get('drop', []) for t in h] + [s['b'] + s.get('tail', .10)]; y = np.zeros(0)
            for a, b in zip(E[::2], E[1::2]):   # the pieces of the sentence; 10 ms from one into the next (they meet in silence)
                z = x[int(a * sr):int(b * sr)].copy(); n = int(.010 * sr)
                if len(y): r = np.linspace(0, 1, n); y[-n:] = y[-n:] * (1 - r) + z[:n] * r; z = z[n:]
                y = np.concatenate([y, z])
            n = int(.012 * sr); y[:n] *= np.linspace(0, 1, n); n = int(.08 * sr); y[-n:] *= np.linspace(1, 0, n) ** 1.5
            sf.write(d + '/a.wav', y, sr); ff(d + '/a.wav', d + '/b.wav', f'atempo={k}'); z, _ = sf.read(d + '/b.wav')   # not rubberband: it made the voice sound like a robot (score 1.6 instead of 4.2)
            i = int((s['at'] - .03 / k) * SR); z = z[max(0, -i):]; i = max(0, i); z = z[:N - i]; o[i:i + len(z)] += z * 10 ** (s.get('db', 0) / 20)
            W += [[w, round(s['at'] + (t0 - s['a'] - gone(t0)) / k, 3), round(s['at'] + (t1 - s['a'] - gone(t1)) / k, 3)] for w, t0, t1 in s['words']]; ends[s['id']] = round(s['at'] + (s['b'] - s['a'] - gone(s['b'])) / k, 3)
        sf.write(d + '/r.wav', o, SR); ff(d + '/r.wav', d + '/e.wav', P.get('eq', EQ)); y = fill(sf.read(d + '/e.wav')[0], SR, P.get('fill', 1)); y = deess(y, SR, P.get('ess', -10)); n = int(.02 * SR); r = np.sqrt((y[:N // n * n].reshape(-1, n) ** 2).mean(1)); y *= .11 / np.median(r[r > r.max() * .1]); sf.write(d + '/g.wav', y, SR, subtype='FLOAT'); ff(d + '/g.wav', d + '/f.wav', PRESS); sf.write(outw, sf.read(d + '/f.wav')[0], SR)
    json.dump({'length': P['length'], 'at': {s['id']: s['at'] for s in P['parts']}, 'end': ends, 'words': W}, open(outj, 'w'), ensure_ascii=False, indent=0)


if __name__ == '__main__': cut(*sys.argv[1:5])
