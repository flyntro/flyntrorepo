# voice.py: the speech of an ad, made on our own computer (no service, no account, nothing to pay)
#   voice.py say <jobs.json> <folder>                            takes of the whole text, one call = one voice
#       jobs.json: [{"name": "A", "lang": "Spanish", "text": "…", "voice": "Adult Mexican woman, about 28, warm …", "n": 2, "seed": 21}]
#   voice.py cut <take.wav> <plan.json> <out.wav> <times.json>   every sentence on its beat, a little faster, and the time of every word for es.js and music-es.py
#       plan.json: {"speed": 1.06, "length": 31.0, "parts": [{"id": "a", "a": .02, "b": 1.45, "at": .06, "words": [["Esta", 0, .28], …]}, …]}   (a, b, words = seconds in the take, at = second in the ad)
# say: pip install qwen-tts, model Qwen/Qwen3-TTS-12Hz-1.7B-VoiceDesign (Apache 2.0, about 4.5 GB, VOICE_MODEL = its folder), about 6 minutes for two takes on 4 cores. cut: numpy, scipy, soundfile, ffmpeg.
import sys, os, json, subprocess, tempfile, numpy as np, soundfile as sf
SR = 48000


def say(jobs, out):
    import torch; from qwen_tts import Qwen3TTSModel
    os.makedirs(out, exist_ok=True); m = Qwen3TTSModel.from_pretrained(os.environ.get('VOICE_MODEL', 'Qwen/Qwen3-TTS-12Hz-1.7B-VoiceDesign'), device_map='cpu', dtype=torch.float32)
    for j in json.load(open(jobs)):
        n = j.get('n', 1); torch.manual_seed(j.get('seed', 1)); w, sr = m.generate_voice_design(text=[j['text']] * n, language=[j['lang']] * n, instruct=[j['voice']] * n)
        for i, x in enumerate(w): sf.write(f"{out}/{j['name']}-{i}.wav", x, sr); print(j['name'], i, round(len(x) / sr, 2), 's', flush=True)


def presence(x, sr):
    """The model leaves a hole between 4.7 and 6.2 kHz (the voice sounds like behind a cloth): it is filled with the harmonics of the band below, and a little air is put above 11 kHz."""
    from scipy.signal import butter, sosfiltfilt, welch
    bp = lambda y, a, b, o=4: sosfiltfilt(butter(o, [a, b], 'band', fs=sr, output='sos'), y); env = lambda y: np.maximum(sosfiltfilt(butter(1, 60, 'low', fs=sr, output='sos'), np.abs(y)), 1e-5)
    def dens(y, a, b): f, P = welch(y, sr, nperseg=4096); return 10 * np.log10(P[(f >= a) & (f < b)].mean() + 1e-16)
    a = bp(x, 2350, 3600); h = bp(a * a / env(a), 4650, 7400, 3); h *= 10 ** ((dens(x, 3700, 4500) - 7 - dens(h, 4900, 6000)) / 20)
    b = bp(x, 5600, 8000); k = bp(b * b / env(b), 11000, 15500, 3); k *= 10 ** ((dens(x, 8000, 10000) - 5 - dens(k, 11500, 15000)) / 20)
    y = x + h + k; return y * min(1, .89 / np.abs(y).max())


def cut(src, plan, outw, outj):
    P = json.load(open(plan)); x, sr = sf.read(src); v = P['speed']; N = int(P['length'] * SR); o = np.zeros(N); W = []; ff = lambda a, b, f: subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', a, '-af', f, '-ar', str(SR), b], check=True)
    with tempfile.TemporaryDirectory() as d:
        for s in P['parts']:
            k = s.get('k', v); y = x[max(0, int((s['a'] - .03) * sr)):int((s['b'] + .10) * sr)].copy(); n = int(.012 * sr); y[:n] *= np.linspace(0, 1, n); n = int(.08 * sr); y[-n:] *= np.linspace(1, 0, n) ** 1.5
            sf.write(d + '/a.wav', y, sr); ff(d + '/a.wav', d + '/b.wav', f'atempo={k}'); z, _ = sf.read(d + '/b.wav')   # not rubberband: it made the voice sound like a robot (score 1.6 instead of 4.2)
            i = int((s['at'] - .03 / v) * SR); z = z[max(0, -i):]; i = max(0, i); z = z[:N - i]; o[i:i + len(z)] += z * 10 ** (s.get('db', 0) / 20)
            W += [[w, round(s['at'] + (t0 - s['a']) / k, 3), round(s['at'] + (t1 - s['a']) / k, 3)] for w, t0, t1 in s['words']]
        sf.write(d + '/r.wav', o, SR); ff(d + '/r.wav', d + '/f.wav', 'highpass=f=85,equalizer=f=260:t=q:w=1:g=-1.5,equalizer=f=4200:t=q:w=1.1:g=2.2,treble=g=2.5:f=9000,deesser=i=.25:m=.5:f=.5,acompressor=threshold=-21dB:ratio=2.4:attack=8:release=110:makeup=3,alimiter=limit=.89:level=false')
        sf.write(outw, presence(sf.read(d + '/f.wav')[0], SR), SR)
    json.dump({'length': P['length'], 'at': {s['id']: s['at'] for s in P['parts']}, 'end': {s['id']: round(s['at'] + (s['b'] - s['a']) / s.get('k', v), 3) for s in P['parts']}, 'words': W}, open(outj, 'w'), ensure_ascii=False, indent=0)


{'say': say, 'cut': cut}[sys.argv[1]](*sys.argv[2:])
