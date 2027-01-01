# TikTok ads (1080 x 1920, 60 frames per second)
Made from the app's own globe data, jet and logo; music and sounds are made by our own scripts (no licence needed).
Texts stay inside x 130..920, y 240..1400, free of the TikTok tabs, buttons and caption (`…html#safe` or `SAFE=1` shows these areas, `#play` plays it).
The videos themselves are not in the repository (40 to 70 MB each).

| Ad | Files |
|---|---|
| English, 22 s, no speech | `ad.html`, `ad.js`, `music.py` |
| Spanish (Latin America), 31 s, a voice speaks: Mexico City to Paris, 100 % free | `es.html`, `es.js`, `es-voice.m4a` (finished speech), `es-voice.json` (time of every word), `music-es.py`, `voice.py` |
| both | `world.js` (Earth, city lights, jet, sky, lines), `render.cjs` (draws the frames; needs `NODE_PATH=$(npm root -g)`) |

## English

    node render.cjs stills 0,3,9 out/
    SS=2 node render.cjs video 60 silent.mp4      (SS=2: drawn with twice the pixels, calm edges; about 8 minutes)
    python3 -I music.py m.wav
    ffmpeg -i silent.mp4 -i m.wav -af "bass=g=-3.5:f=110,treble=g=3.5:f=4500,volume=-3dB,alimiter=limit=0.72:level=false:attack=3:release=60" -c:v copy -c:a aac -b:a 256k -movflags +faststart -t 22 flyntro-tiktok-ad.mp4

## For every ad
The jet: drawn from both sides (many of its triangles face inwards), the camera always on its right side so it flies from left to right in every scene, its light fixed in the world and not on the camera.
Otherwise it looks like an optical illusion when it turns. `jetInfo()` in the page says where its nose and tail are on the screen.

A change in `world.js` is a change in both ads: look at stills of both.

## Spanish
The speech leads: every word on the screen, every letter of the departure board and the cuts of the music follow `es-voice.json`.

    PAGE=es.html node render.cjs stills 0,8.5,20.9 out/
    PAGE=es.html node render.cjs data data.json               (times of the flipping letters and of the cuts, for the sounds)
    ffmpeg -i es-voice.m4a voice.wav
    python3 music-es.py voice.wav data.json mix.wav           (numpy, scipy, soundfile; about 10 s; -13.6 LUFS, the band steps back while the voice speaks)
    SS=2 PAGE=es.html node render.cjs video 60 silent.mp4     (1,860 frames)
    ffmpeg -i silent.mp4 -i mix.wav -c:v copy -c:a aac -b:a 256k -movflags +faststart flyntro-tiktok-es.mp4

**The voice** is made with Qwen3-TTS (Apache 2.0, free for ads) on our own computer, described in words; `voice.py` has the two steps (`say`, `cut`). Chosen take: seed 21, first of two.
- Text: Esta app te sube a un avión… ¡y no te dice a dónde vas! Tocas un botón en México… ¡y despegas! ¿A dónde? ¿Con quién? ¡Es sorpresa! ¡Aterrizas en París! Ahí está Emma. Ella te enseña francés, tú le enseñas español… ¡y ya tienes una amiga en Francia! ¿Y cuánto cuesta? ¡Nada! Es cien por ciento gratis. Sin pagos. Sin suscripciones. Sin anuncios. Se llama Flaintro. Descárgala gratis en Google Play. ¿Y tú? ¿Dónde vas a aterrizar? ("Flaintro" is how the model says Flyntro)
- Voice: Adult Mexican woman, about 28, warm medium-low voice, slightly husky and very natural. She smiles while speaking and tells a friend about something amazing. Relaxed confidence, quick conversational pace, real emotion, no shouting. Neutral Latin American Spanish, studio microphone close to the mouth.
- One call = one voice: the whole text in one take, never sentence by sentence. Then read it back with a speech recogniser (every word must be right) and compare the takes with a naturalness score (UTMOS: this one 4.3 of 5, others 2.1 to 3.5).

**Rules for an ad with speech**: the voice talks to the viewer ("you") and never plays a user who tells a story of its own (that would be an invented review). Emma is made with AI, and so is the voice: the small line in the Emma scene says so, and the AI switch in TikTok must be on. No button that looks as if it could be pressed, except inside the phone. Only what is true of the app (no payments, no subscriptions, no ads).
