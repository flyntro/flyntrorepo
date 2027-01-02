# check.py <language> <wav…>: is every word right, and does it sound like a person?
#   words that a recogniser hears (Whisper large-v3-turbo, MIT), how sure it is, words a second, pitch, and the naturalness from 1 to 5 (UTMOS; good voices of this kind 3.7 to 4.3, silence between the sentences pulls it down)
#   VOICE_MODELS/asr = the Whisper model for faster-whisper, VOICE_MODELS/mos/utmos-cpu.jit (optional; only with a torch that still has torch.jit.load: 2.6 has it, 2.16 not; without it "natural" stays 0). pip install faster-whisper librosa soundfile torch
import sys, os, numpy as np, soundfile as sf, librosa, torch
from faster_whisper import WhisperModel
M = os.environ.get('VOICE_MODELS', os.path.dirname(os.path.abspath(__file__)) + '/models'); A = WhisperModel(M + '/asr', device='cpu', compute_type='int8', cpu_threads=3); U = torch.jit.load(M + '/mos/utmos-cpu.jit', map_location='cpu') if hasattr(torch.jit, 'load') and os.path.exists(M + '/mos/utmos-cpu.jit') else None
for f in sys.argv[2:]:
    x, sr = sf.read(f, dtype='float32'); x = x if x.ndim == 1 else x.mean(1); y = librosa.resample(x, orig_sr=sr, target_sr=16000); S, _ = A.transcribe(y, language=sys.argv[1], beam_size=5, word_timestamps=True, condition_on_previous_text=False); W = [w for s in S for w in s.words]; p = librosa.pyin(y, fmin=65, fmax=450, sr=16000)[0]; p = p[~np.isnan(p)]; n = 5 * 16000
    with torch.no_grad(): q = [round(float(U(torch.tensor((np.clip(y[i:i + n], -1, 1) * 32767).astype('int16'))[None]).mean()), 1) for i in range(0, max(1, len(y) - n // 2), n)] if U else []
    print(f'{os.path.basename(f)} {len(x) / sr:.1f} s, {len(W) / max(.1, W[-1].end - W[0].start):.1f} words a second, pitch {np.median(p):.0f} Hz, sure {np.mean([w.probability for w in W]):.2f}, natural {np.mean(q) if q else 0:.1f} {q}\n  ', ''.join(w.word for w in W).strip(), '\n   not sure:', [w.word.strip() for w in W if w.probability < .6], flush=True)
