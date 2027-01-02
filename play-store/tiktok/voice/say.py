# say.py <ad> <folder>: the voice of an ad, made on our own computer as written in voices.json (no service, no account, nothing to pay; only programs whose licence allows ads)
#   It writes <folder>/<ad>-take.wav and, for sentences that are said again in the same voice, <folder>/<ad>-<ids>.wav. Then: align.py, plan.py, cut.py.
#   VOICE_MODELS = the folder with the models: vd (Qwen/Qwen3-TTS-12Hz-1.7B-VoiceDesign), base (Qwen/Qwen3-TTS-12Hz-1.7B-Base), vox (openbmb/VoxCPM2), kokoro-sq (llafazani/kokoro-shqip); all Apache 2.0.
#   Every program wants its own Python: pip install qwen-tts | voxcpm | kokoro. 5 to 8 GB of memory, 2 to 6 minutes for a take on 4 cores (bf16: processors with AMX or AVX512-BF16).
# A voice is always described in words (an invented voice). Never copy the voice of a real person.
import sys, os, json, torch, soundfile as sf
D = os.path.dirname(os.path.abspath(__file__)); M = os.environ.get('VOICE_MODELS', D + '/models'); torch.set_num_threads(int(os.environ.get('TH', 4)))


def qwen(ad, V, out):
    from qwen_tts import Qwen3TTSModel
    take = f'{out}/{ad}-take.wav'
    if not os.path.exists(take):   # one call = one voice: the whole text at once. max_new_tokens, because once in a while a take never ends
        m = Qwen3TTSModel.from_pretrained(M + '/vd', device_map='cpu', dtype=torch.bfloat16); torch.manual_seed(V['seed']); w, sr = m.generate_voice_design(text=[V['text']], language=[V['language']], instruct=[V['voice']], max_new_tokens=580); sf.write(take, w[0], sr); del m
    if not V.get('again'): return
    m = Qwen3TTSModel.from_pretrained(M + '/base', device_map='cpu', dtype=torch.bfloat16); x, sr = sf.read(take, dtype='float32'); a, b, said = V['sample']; P = m.create_voice_clone_prompt(ref_audio=(x[int(a * sr):int(b * sr)], sr), ref_text=said)   # the sample is a piece of our own take
    for ids, (text, seed) in V['again'].items(): torch.manual_seed(seed); w, sr = m.generate_voice_clone(text=text, language=V['language'], voice_clone_prompt=P, max_new_tokens=120); sf.write(f"{out}/{ad}-{ids.replace(' ', '')}.wav", w[0], sr)


def vox(ad, V, out):   # Turkish: Qwen does not speak it
    from voxcpm import VoxCPM
    m = VoxCPM.from_pretrained(M + '/vox', load_denoiser=False); torch.manual_seed(V['seed']); w = m.generate(text=f"({V['voice']}){V['text']}", cfg_value=2.0, inference_timesteps=10, normalize=False, denoise=False); sf.write(f'{out}/{ad}-take.wav', w, m.tts_model.sample_rate)


def albanian(ad, V, out):
    import say_sq; say_sq.take(M + '/kokoro-sq', V, f'{out}/{ad}-take.wav')


if __name__ == '__main__':
    ad, out = sys.argv[1:3]; V = json.load(open(D + '/voices.json'))[ad]; os.makedirs(out, exist_ok=True); sys.path.insert(0, D); sys.dont_write_bytecode = True; {'qwen': qwen, 'vox': vox, 'albanian': albanian}[V['program']](ad, V, out)
