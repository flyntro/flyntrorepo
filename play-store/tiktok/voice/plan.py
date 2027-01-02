# plan.py <ad> <folder>: lays the sentences on the beat (texts.py GRID) and writes <folder>/<ad>-plan.json for cut.py
#   Every anchor stands on its beat. In a group a sentence may begin later when the one before is long; pauses inside a sentence are shortened first, only then the speech gets faster (more than about 1.2 sounds hurried: say it again instead).
#   voices.json "plan": speed = of the whole speech, later = the end (name, button) begins so many seconds later (.6 = one beat); "sound" = settings for cut.py
import sys, os, json, numpy as np, soundfile as sf
D = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, D); sys.dont_write_bytecode = True; from texts import GRID, LENGTH, HUNDRED
GROUPS = [('a b', 3.12), ('c', 4.74), ('d', 5.92), ('e', 6.82), ('f', 7.72), ('g', 9.0), ('h', 11.02), ('i i2', 13.72), ('j', 19.72), ('k', 20.92), ('l', 21.7), ('m', 23.33), ('n', 24.52), ('o', 25.72), ('p', 27.2), ('q r', 30.7), ('s t', 32.75)]   # … and where it has to be over


def holes(x, sr, s):   # quiet stretches between two words of a sentence (never inside a word: the closed lips of a p or t are silent too)
    h = int(.005 * sr); a = s['a']; z = x[int(a * sr):int(s['b'] * sr)]; e = np.sqrt(np.convolve(z ** 2, np.ones(3 * h) / (3 * h), 'same'))[::h]; th = np.percentile(e, 90) * .085; o = []; i = 0; W = s['words']
    while i < len(e):
        j = i
        while j < len(e) and e[j] < th: j += 1
        p, q = a + i * .005, a + j * .005
        if q - p > .075 and i > 0 and j < len(e) and any(p - .05 < w[2] < q + .06 or p - .06 < v[1] < q + .05 for w, v in zip(W, W[1:])): o.append((p, q))
        i = j + 1
    return o


def plan(ad, take, times, V=1.0, later=0, gap=.07, keep=.055):
    P = {s['id']: s for s in json.load(open(times))}; x, sr = sf.read(take); x = x if x.ndim == 1 else x.mean(1); parts = []; late = last = 0; G = {k: v + (later if k in 'st' else 0) for k, v in GRID.items()}
    for ids, end in GROUPS:
        ids = ids.split(); k = V; early = False; C = {i: [] for i in ids}; end += later if ids[0] in 'qs' else 0; end = end + late if ids[0] in 'nop' else end; end = min(end, 27.24) if ids == ['p'] else end
        def lay(k):   # start of every sentence of the group, and the end of the last one
            t = []; free = 0
            for i in ids:
                s = P[i]; d = (s['b'] - s['a'] - sum(b - a for a, b in C[i])) / k; at = G[i] + (late if i in 'nop' else 0)
                if i == 'm': w = next(w for w in s['words'] if w[0] == HUNDRED[ad]); at = 22.2 - (w[1] - s['a'] - sum(min(b, w[1]) - a for a, b in C[i] if a < w[1])) / k
                if i == 'c' and early: at = max(2.9, last + .09)
                at = max(at, free); t.append((i, at, d)); free = at + d + gap
            return t, free - gap
        t, e = lay(k)
        for a, b, i in sorted(((a, b, i) for i in ids for a, b in holes(x, sr, P[i])), key=lambda h: h[0] - h[1]):   # the long pauses first
            c = min(b - a - keep, (e - end) * k)
            if c > .02: m = (a + b) / 2; C[i].append([round(m - c / 2, 3), round(m + c / 2, 3)]); t, e = lay(k)
        if ids == ['c'] and (e - t[0][1]) / (end - t[0][1]) * k > V + .08: early = True; t, e = lay(k)   # better a little faster than off the beat; much faster: begin earlier
        while e > end and k < 2.2: k += .005; t, e = lay(k)
        if ids == ['m'] and k > max(1.1, V + .04):   # the list of what it does not cost may begin half a beat later
            late = .3; k = V; end = 23.63; t, e = lay(k)
            while e > end and k < 2.2: k += .005; t, e = lay(k)
        last = t[-1][1] + t[-1][2]; print(f"{' '.join(ids):5} x{k:.2f}", ' '.join(f'{i} {at:.2f}-{at + d:.2f}' for i, at, d in t), f'(until {end:.2f})', '   FAST' if k > V + .1 else '')
        parts += [dict(id=i, a=P[i]['a'], b=P[i]['b'], at=round(at, 3), k=round(k, 3), drop=sorted(C[i]), words=[w[:3] for w in P[i]['words']]) for i, at, d in t]
    return dict(speed=V, length=round(LENGTH + later, 3), parts=parts)


if __name__ == '__main__':
    ad, out = sys.argv[1:3]; V = json.load(open(D + '/voices.json'))[ad]; p = plan(ad, f'{out}/{ad}.wav', f'{out}/{ad}.json', V['plan']['speed'], V['plan'].get('later', 0)); p.update(V.get('sound', {})); json.dump(p, open(f'{out}/{ad}-plan.json', 'w'), ensure_ascii=False)
