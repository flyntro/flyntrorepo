# align.py <ad> <folder>: puts the known speech on the sound: the exact time of every word of <folder>/<ad>-take.wav and of the sentences that were said again (<ad>-<ids>.wav)
#   It writes <folder>/<ad>.wav (take + repeated sentences) and <folder>/<ad>.json = [{"id", "a", "b", "words": [[word, start, end], …]}, …], and prints how clearly every word is heard (0 to 1).
#   VOICE_MODELS/ph = facebook/wav2vec2-lv-60-espeak-cv-ft (Apache 2.0). pip install transformers librosa soundfile
#   sounds.json = the sounds of every word (align.py sounds makes it again with espeak: pip install phonemizer espeakng_loader)
import sys, os, json, re, numpy as np, soundfile as sf
D = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, D); sys.dont_write_bytecode = True; from texts import T, NAME
M = os.environ.get('VOICE_MODELS', D + '/models') + '/ph'
LANG = {'sq': 'sq', 'fr': 'fr-fr', 'tr': 'tr', 'pt': 'pt-br', 'de': 'de'}
OWN = {'fr': {'y': 'j', 'un': 'ɛ̃', 'Play': 'p l ɛ', 'Hugo': 'y ɡ o', 'pub': 'p y b'}, 'tr': {'Google': 'ɡ u ɡ ɯ l', 'Play’den': 'p l e j d ɛ n'}, 'pt': {'É': 'ɛ', 'e': 'i', 'E': 'i', 'app': 'ɛ p i', 'Google': 'ɡ u ɡ o w'},
       'sq': {'Google': 'ɡ u ɡ ə l', 'Play': 'p l e j', 'Ky': 'k y', 'ia': 'j a', 'shoqe': 'ʃ ɔ c ɛ', 'Quhet': 'c u h ɛ t', 'shqiptare': 'ʃ c i p t a r ɛ', 'njëqind': 'ɲ ə c i n d', 'qind': 'c i n d', 'Ajo': 'a j ɔ', 'ajo': 'a j ɔ'}}   # where espeak is wrong
# sounds that count together, because the recogniser mixes them up
FAM = 'a ɑ ɐ æ aː ɑː ä|ɛ e ɛː eː æ eɪ ɛɪ ẽ|ɔ o ɒ oː ɔː oʊ əʊ o̞|ə ʌ ɜ ɐ œ ø ɚ ɵ ᵻ ɯ ɨ|i iː ɪ j ɨ|u uː ʊ w ɯ|y yː ʉ ɨ ø|c tɕ tʃ kʲ tʃʲ|ɟ dʑ dʒ ɡʲ|tʃ tɕ tʃʲ ts tʃː|dʒ dʑ ɟ tʃ|r ɾ rː ɹ ʁ ɻ rʲ|ɾ r ɹ ʁ ɽ|ʁ r χ x ɾ ɣ ɹ|ð d θ z v|h x ç ħ χ|ɫ l ɭ lː|l ɫ ɭ ʎ|w u ʊ v|j i ʝ ɪ|ɪ i e ᵻ|ʊ u o|æ a ɐ ɛ ə|ɔ̃ ɑ̃ õ ɔ|ɑ̃ ɔ̃ ɑ ɐ̃|ɛ̃ æ ɛ ɑ̃ œ̃ ẽ|ɐ̃ ɐ ə ɑ̃|eɪ e ɛ|aɪ a ai|ŋ n m|n ŋ n̩ nʲ|ɲ nʲ n|ʃ ʂ s ɕ|ʒ ʐ z ʑ|œ ø ɜ ə ɛ|ø œ øː ɵ|y ʏ|ɯ ɨ ə i ɪ|øː ø œ|ɔø ɔɪ|eː e iː|oː o uː|ɜ ɐ ə ɚ|ɡ k ɣ|b p β v|d t ɾ|v ʋ f w β|s z|z s|t d ʈ|k ɡ kʰ|p b pʰ'


def sounds():
    import espeakng_loader
    os.environ.setdefault('PHONEMIZER_ESPEAK_LIBRARY', espeakng_loader.get_library_path())
    from phonemizer.backend.espeak.wrapper import EspeakWrapper; EspeakWrapper.set_library(espeakng_loader.get_library_path()); EspeakWrapper.set_data_path(espeakng_loader.get_data_path())
    from phonemizer.backend import EspeakBackend; from phonemizer.separator import Separator
    o = {}
    for l, S in T.items():
        be = EspeakBackend(LANG[l], with_stress=False, language_switch='remove-flags'); o[l] = []
        for k, s in S:
            for w in [w for w in s.replace('\u00a0', ' ').split(' ') if re.search(r'\w', w)]:
                c = w.strip(',.!?…:'); p = be.phonemize([w.replace('Flyntro', NAME[l])], separator=Separator(phone=' ', word=' # ', syllable=''), strip=True)[0].replace('#', ' ').split(); p = OWN[l][c].split() if c in OWN.get(l, {}) else p; o[l].append([k, c, [q.replace('y', 'i') for q in p] if l == 'pt' else p])
    json.dump(o, open(D + '/sounds.json', 'w'), ensure_ascii=False, separators=(',', ':'))


class Ear:
    def __init__(s):
        import torch; from transformers import Wav2Vec2ForCTC
        torch.set_num_threads(3); s.torch = torch; s.V = json.load(open(M + '/vocab.json')); s.m = Wav2Vec2ForCTC.from_pretrained(M).eval(); s.name = {v: k for k, v in s.V.items()}; s.blank = s.V['<pad>']; s.fam = {}
        for g in FAM.split('|'): g = g.split(); s.fam.setdefault(g[0], set()).update(s.V[x] for x in g if x in s.V)

    def ids(s, p):
        for q in [p, p.replace('ː', ''), p.replace('ʲ', ''), re.sub('[\u0300-\u036f]', '', p)]:
            if q in s.V: return [s.V[q]]
        return [s.V[c] for c in p if c in s.V]

    def hear(s, y):   # how likely every sound is, every 20 ms; in pieces of 12 s that overlap
        H = 12 * 16000; O = 16000; L = []
        with s.torch.no_grad():
            for i in range(0, len(y), H): a = max(0, i - O); z = y[a:i + H + O]; z = (z - z.mean()) / (z.std() + 1e-7); q = s.torch.log_softmax(s.m(s.torch.tensor(z)[None]).logits[0], -1); f = (i - a) // 320; L.append(q[f:f + min(H, len(y) - i) // 320])
        return s.torch.cat(L).numpy()

    def put(s, E, W):   # the best way through: silence, sound, silence, sound …; between words a silence may be long
        tok = []; own = []
        for i, w in enumerate(W):
            for p in w[2]:
                for k in s.ids(p): tok.append(k); own.append(i)
        G = E.copy()
        for k in set(tok): G[:, k] = np.log(np.exp(E[:, sorted(s.fam.get(s.name[k], set()) | {k})]).sum(1) + 1e-9)
        n = len(tok); N = 2 * n + 1; lab = np.full(N, s.blank); lab[1::2] = tok; X = len(E); C = np.full(N, -1e9); C[0] = G[0, s.blank]; C[1] = G[0, tok[0]]; B = np.zeros((X, N), np.int8); skip = (np.arange(N) % 2 == 1) & (np.concatenate([[-1, -1], lab[:-2]]) != lab)
        for t in range(1, X): m = np.stack([C, np.concatenate([[-1e9], C[:-1]]), np.where(skip, np.concatenate([[-1e9, -1e9], C[:-2]]), -1e9)]); k = m.argmax(0); C = m[k, np.arange(N)] + G[t, lab]; B[t] = k
        q = N - 1 if C[-1] > C[-2] else N - 2; P = np.zeros(X, int)
        for t in range(X - 1, -1, -1): P[t] = q; q -= int(B[t, q])
        R = []
        for i in range(len(W)): J = [j for j in range(n) if own[j] == i]; f = [t for t in range(X) if P[t] % 2 == 1 and P[t] // 2 in J]; R.append((f[0] * .02, (f[-1] + 1) * .02, float(np.mean([max((np.exp(G[t, tok[j]]) for t in range(X) if P[t] == 2 * j + 1), default=0) for j in J]))))
        return R


def edges(y, a, b, lo, hi):   # where a sentence really begins and ends (loudness)
    h = 80; e = np.sqrt(np.convolve(y ** 2, np.ones(320) / 320, 'same'))[::h]; th = np.percentile(e[int(a * 200):int(b * 200) + 1], 90) * .05; i = int(a * 200); j = min(len(e) - 1, int(b * 200)); hi = min(len(e) - 1, int(hi * 200))
    while i > int(lo * 200) and e[i - 1] > th: i -= 1
    while i < int(b * 200) and e[i] <= th: i += 1
    while j < hi and e[j] > th: j += 1
    while j > i and e[j - 1] <= th: j -= 1
    return i / 200, j / 200


def times(ear, ad, f, only=None):   # only = the sentences that are in this file
    import librosa
    x, sr = sf.read(f, dtype='float32'); x = x if x.ndim == 1 else x.mean(1); y = librosa.resample(x, orig_sr=sr, target_sr=16000); W = [w for w in json.load(open(D + '/sounds.json'))[ad] if not only or w[0] in only]; R = ear.put(ear.hear(y), W); o = []
    for k in dict.fromkeys(w[0] for w in W):
        I = [i for i, w in enumerate(W) if w[0] == k]; a, b = edges(y, R[I[0]][0], R[I[-1]][1], R[I[0] - 1][1] if I[0] else 0, R[I[-1] + 1][0] if I[-1] + 1 < len(W) else len(y) / 16000); w = [[W[i][1], R[i][0], R[i][1], round(R[i][2], 2)] for i in I]; w[0][1] = a; w[-1][2] = max(b, w[-1][1] + .05)
        for i in range(len(w) - 1): w[i][2] = max(w[i][2], w[i + 1][1]) if w[i + 1][1] - w[i][2] < .12 else w[i][2]
        o.append(dict(id=k, a=round(a, 3), b=round(b, 3), words=[[q[0], round(q[1], 3), round(q[2], 3), q[3]] for q in w]))
    return o


def albanian(f):   # the model wrote the time of every word; a sentence is cut in the silence that is really there
    x, sr = sf.read(f); W = json.load(open(f + '.json')); h = int(.005 * sr); e = np.sqrt(np.convolve(x ** 2, np.ones(3 * h) / (3 * h), 'same'))[::h]; K = []; n = 0
    def quiet(lo, hi):   # the longest silence between two sentences
        q = e[int(max(0, lo) / .005):int(hi / .005)] < .006; best = (0, 0); i = 0
        while i < len(q):
            j = i
            while j < len(q) and q[j]: j += 1
            best = max(best, (i, j), key=lambda b: b[1] - b[0]); i = j + 1
        return max(0, lo) + best[0] * .005, max(0, lo) + best[1] * .005
    for k, s in T['sq']: m = len(s.split()); K.append((k, s.split(), W[n:n + m])); n += m
    assert n == len(W), 'the spoken words are not those of texts.py'
    cut = [(0, quiet(0, K[0][2][0][1] + .1)[1])] + [quiet(p[2][-1][1] + .05, q[2][0][1] + .12) for p, q in zip(K, K[1:])] + [(quiet(K[-1][2][-1][1] + .05, len(x) / sr)[0], 0)]
    return [dict(id=k, a=round(cut[i][1], 3), b=round(cut[i + 1][0], 3), words=[[t.strip(',.!?…:'), round(max(cut[i][1], r[1]), 3), round(min(cut[i + 1][0], r[2]) if z < len(ws) - 1 else cut[i + 1][0], 3)] for z, (t, r) in enumerate(zip(ws, q))]) for i, (k, ws, q) in enumerate(K)]


def main(ad, out):
    V = json.load(open(D + '/voices.json'))[ad]; f = f'{out}/{ad}-take.wav'; x, sr = sf.read(f); x = x if x.ndim == 1 else x.mean(1); parts = [x]; t = len(x) / sr
    if V['program'] == 'albanian': J = {s['id']: s for s in albanian(f)}
    else: ear = Ear(); J = {s['id']: s for s in times(ear, ad, f)}
    def level(y): n = int(.02 * sr); r = np.sqrt((y[:len(y) // n * n].reshape(-1, n) ** 2).mean(1)); return np.median(r[r > r.max() * .15])
    for ids in V.get('again', {}):   # the repeated sentences come behind the take, as loud as the take
        g = f"{out}/{ad}-{ids.replace(' ', '')}.wav"; y, _ = sf.read(g); z = np.zeros(int(.4 * sr)); parts += [z, y * level(x) / level(y)]; t += len(z) / sr
        for s in times(ear, ad, g, ids.split()): J[s['id']] = dict(id=s['id'], a=round(s['a'] + t, 3), b=round(s['b'] + t, 3), words=[[w[0], round(w[1] + t, 3), round(w[2] + t, 3), w[3]] for w in s['words']])
        t += len(y) / sr
    sf.write(f'{out}/{ad}.wav', np.concatenate(parts), sr); json.dump([J[k] for k, _ in T[ad]], open(f'{out}/{ad}.json', 'w'), ensure_ascii=False); W = [w for s in J.values() for w in s['words'] if len(w) > 3]
    if W: print(ad, 'heard', round(float(np.mean([w[3] for w in W])), 2), 'weak:', [(w[0], w[3]) for w in W if w[3] < .45])


if __name__ == '__main__': sounds() if sys.argv[1] == 'sounds' else main(*sys.argv[1:3])
