# say_sq.py: Albanian speech with the open model "Kokoro shqip" (llafazani/kokoro-shqip, Apache 2.0; its voices are synthetic). Our own reader, used by say.py.
#   It also writes <take>.json = [[word, start, end], …]: the model itself knows how long every sound is.
import json, numpy as np, torch, soundfile as sf
SR = 24000
# Albanian is written as it is spoken: two letters for one sound first, then the single letters. The signs are those of this model (one sign for c, ç, x, xh, and ɰ for ll: "mallin" with a dark l, not "malin")
TWO = {'dh': 'ð', 'gj': 'ɟ', 'll': 'ɰ', 'nj': 'ɲ', 'rr': 'r', 'sh': 'ʃ', 'th': 'θ', 'xh': 'ʤ', 'zh': 'ʒ'}
ONE = dict(zip('abcdefghijklmnopqrstuvxyz', ['a', 'b', 'ʦ', 'd', 'ɛ', 'f', 'ɡ', 'h', 'i', 'j', 'k', 'l', 'm', 'n', 'ɔ', 'p', 'c', 'ɾ', 's', 't', 'u', 'v', 'ʣ', 'y', 'z'])) | {'ç': 'ʧ', 'ë': 'ə'}


def sounds(w):
    w = w.lower().replace("'", '').replace('’', ''); o = ''; i = 0
    while i < len(w):
        if w[i:i + 2] in TWO: o += TWO[w[i:i + 2]]; i += 2
        else: o += ONE.get(w[i], w[i] if w[i] in ';:,.!?…' else ''); i += 1
    return o


def speak(m, folder, text, voice='agon', speed=1, lively=1, pause=0):
    pack = torch.load(f'{folder}/voices/{voice}.pt', weights_only=True).float(); P = []; W = []   # every word with the places of its sounds
    for k, w in enumerate(text.split()):
        if k: P.append(' ')
        a = len(P); P += [p for p in sounds(w) if p in m.vocab]; W.append([w, a, len(P)])
    ids = torch.tensor([[0, *[m.vocab[p] for p in P], 0]]); st = pack[min(509, len(P) - 1)]; T = ids.shape[1]
    with torch.no_grad():
        ln = torch.tensor([T]); mask = torch.zeros(1, T, dtype=torch.bool); d_en = m.bert_encoder(m.bert(ids, attention_mask=(~mask).int())).transpose(-1, -2); s = st[:, 128:]
        d = m.predictor.text_encoder(d_en, s, ln, mask); x, _ = m.predictor.lstm(d); dur = (torch.sigmoid(m.predictor.duration_proj(x)).sum(-1) / speed).round().clamp(min=1).long()[0]
        for i, p in enumerate(P[:-1]):   # a real silence after every sentence, so that it can be cut
            if p in '.!?…' and P[i + 1] == ' ': dur[i + 1] = max(int(dur[i + 1]), pause)
        ix = torch.repeat_interleave(torch.arange(T), dur); al = torch.zeros(1, T, len(ix)); al[0, ix, torch.arange(len(ix))] = 1; f0, n = m.predictor.F0Ntrain(d.transpose(-1, -2) @ al, s)
        v = f0 > 40; c = f0[v].log().median(); f0 = torch.where(v, ((f0.clamp(min=1).log() - c) * lively + c).exp(), f0)   # the melody of the voice wider around its middle
        a = m.decoder(m.text_encoder(ids, ln, mask) @ al, f0, n, st[:, :128]).squeeze().numpy()
    b = np.concatenate([[0], np.cumsum(dur.numpy())]) * len(a) / dur.sum().item() / SR
    return a, [[w, float(b[i + 1]), float(b[j + 1])] for w, i, j in W]


def take(folder, V, out):   # the text in parts (the model takes at most 510 sounds), one after the other
    from kokoro import KModel
    m = KModel(repo_id='llafazani/kokoro-shqip', config=folder + '/config.json', model=folder + '/kokoro-shqip.pth').eval(); o = []; W = []; t = 0
    for p in V['text']: a, w = speak(m, folder, p, V['voice'], V['speed'], V['lively'], V['pause']); z = np.zeros(int(.35 * SR)); o += [a, z]; W += [[q, round(i + t - .08, 3), round(j + t - .08, 3)] for q, i, j in w]; t += (len(a) + len(z)) / SR   # the sound comes .08 s before the time that the model counts
    sf.write(out, np.concatenate(o), SR); json.dump(W, open(out + '.json', 'w'), ensure_ascii=False)
