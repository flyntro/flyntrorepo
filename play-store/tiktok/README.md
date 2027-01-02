# TikTok ads (1080 x 1920, 60 frames per second)
Made from the app's own globe data, jet and logo; music and sounds are made by our own scripts (no licence needed).
Texts stay inside x 118..934, y 236..1420, free of the TikTok tabs, buttons and caption (`…html#safe` or `SAFE=1` shows these areas, `#play` plays it).
The videos themselves are not in the repository (40 to 70 MB each).

| Ad | Files |
|---|---|
| English, 22 s, no speech | `ad.html`, `ad.js`, `music.py` |
| With a voice, 31 to 34 s: Spanish, Albanian, French, Turkish, Portuguese, German | `talk.html`, `talk.js` (one engine for all), `talk-music.py`, `voice/`, `people/`, and for every ad `talk/<ad>.json` (words, cities, cameras, person), `talk/<ad>-voice.json` (time of every spoken word), `talk/<ad>-voice.m4a` (finished speech) |
| all | `world.js` (Earth, city lights, jet, sky, lines), `render.cjs` (draws the frames; needs `NODE_PATH=$(npm root -g)`) |

## For every ad
The jet: drawn from both sides (many of its triangles face inwards), the camera always on its right side so it flies from left to right in every scene, its light fixed in the world and not on the camera.
Otherwise it looks like an optical illusion when it turns. `jetInfo()` in the page says where its nose and tail are on the screen.

A change in `world.js` is a change in every ad: look at stills of each.

## English, without speech

    node render.cjs stills 0,3,9 out/
    SS=2 node render.cjs video 60 silent.mp4      (SS=2: drawn with twice the pixels, calm edges; about 8 minutes)
    python3 -I music.py m.wav
    ffmpeg -i silent.mp4 -i m.wav -af "bass=g=-3.5:f=110,treble=g=3.5:f=4500,volume=-3dB,alimiter=limit=0.72:level=false:attack=3:release=60" -c:v copy -c:a aac -b:a 256k -movflags +faststart -t 22 flyntro-tiktok-ad.mp4

## With a voice
The story is told by the letters of an airport departure board: where to, to whom, how much. You take off in your own big city and land next to somebody far away. In the five ads of 2027-01-01 it is **one of your own people, with a name of your language**, somewhere you did not expect them:

| `<ad>` | From | To | Person | Price on the board |
|---|---|---|---|---|
| `es` (Latin America) | México | París | Emma, 30, from France | $ 499 |
| `sq` | Prishtinë | Tokio | Arta, 27, from Albania | 499 € |
| `fr` | Paris | Bali | Hugo, 29, from France | 499 € |
| `tr` | İstanbul | Seul | Elif, 26, from Türkiye | 499 TL |
| `pt` (Brazil) | São Paulo | Dublin | Lucas, 28, from Brazil | R$ 499 |
| `de` | Berlin | Sydney | Lena, 27, from Germany | 499 € |

The speech leads: every word on the screen, every letter of the board, the cuts and the music follow `talk/<ad>-voice.json`. A word on the screen that is not the spoken one stops the page with an error.

    AD=sq PAGE=talk.html node render.cjs stills 0,8.5,20.9 out/
    AD=sq PAGE=talk.html node render.cjs data data.json             (times of the flipping letters, the cuts and the messages, for the sounds)
    ffmpeg -i talk/sq-voice.m4a voice.wav
    python3 -I talk-music.py sq voice.wav data.json mix.wav         (numpy, scipy, soundfile; -13.7 LUFS, the band steps back while the voice speaks)
    SS=2 AD=sq PAGE=talk.html node render.cjs video 60 silent.mp4   (about 2,000 frames, 12 minutes on 4 cores)
    ffmpeg -i silent.mp4 -i mix.wav -c:v copy -c:a aac -b:a 256k -movflags +faststart flyntro-tiktok-sq.mp4

**The same ad in one more language**: first the speech (below), then `talk/<ad>.json`: words of the boards (6 letters; `"n": 7` for a longer word, like SYDNEY with its flag), cities, way, chat, the app's own words (from `i18n/`), the badge (`play-store/badges/`), the person. Everything has to fit together: name, face, flag, city, country, currency, distance.

**Rules for an ad with speech**
- The voice talks to the viewer ("you") and never plays a user who tells a story of its own: that would be an invented review.
- The voice and the person are made with AI. The films do not say so themselves (owner, 2027-01-02: no line about AI in any language), so **the switch for AI content in TikTok must be on for every upload**.
- No button that looks as if it could be pressed, except inside the phone.
- Only what is true of the app: no payments, no subscriptions, no ads. No dating words, no Thailand (owner).

### The voices (`voice/`)
All are invented voices made on our own computer with programs whose licence (Apache 2.0) allows ads. Never the voice of a real person. `voices.json` holds the recipe of every voice (program, description, seed, text as it is written for the program), `texts.py` the speech as people read it and the beat it stands on.

| Ad | Program |
|---|---|
| `es`, `fr`, `pt`, `de` | Qwen3-TTS-12Hz-1.7B-VoiceDesign: the whole speech in one take. Single sentences that were not clear are said again in the same voice with Qwen3-TTS-12Hz-1.7B-Base |
| `tr` | VoxCPM2 (Qwen does not speak Turkish) |
| `sq` | kokoro-shqip, a synthetic voice made for Albanian |

    export VOICE_MODELS=<folder with the models>          (which ones: first lines of every script)
    python voice/say.py fr work                           the take, 2 to 6 minutes
    python voice/align.py fr work                         the exact time of every word, and how clearly it is heard
    python voice/plan.py fr work                          every sentence on its beat; "FAST" = say it again instead
    python voice/cut.py work/fr.wav work/fr-plan.json work/fr-voice.wav talk/fr-voice.json
    python voice/check.py fr work/fr-voice.wav            is every word right, does it sound like a person (UTMOS, 1 to 5)

- "Flyntro" is written the way each program has to say it ("Flaïntro", "Flayntro", "Flajntro"); on the screen it is always Flyntro.
- One call = one voice: the whole text in one take, never sentence by sentence. Make a few takes (other seeds), read each back (every word must be right) and compare the scores: 3.7 to 4.3 is good.
- A sentence can be up to 1.2 times as fast as it was spoken; more sounds hurried.
- `es` is older than these scripts: seed 21, first of two takes, with this description: Adult Mexican woman, about 28, warm medium-low voice, slightly husky and very natural. She smiles while speaking and tells a friend about something amazing. Relaxed confidence, quick conversational pace, real emotion, no shouting. Neutral Latin American Spanish, studio microphone close to the mouth.

### The persons (`people/`)
Invented people: no real person is shown or copied. All six were made with Z-Image-Turbo (Apache 2.0) on our own computer, 768 x 896 = the shape of the card, so nothing is cut off. **The person stands far enough away** (owner, 2027-01-02: the photos were much too close): from the waist up, the face about one fifth of the width, the place visible on both sides, free sky above the head for the two labels; the yellow label sits on the chest, never on the face; in the round picture of the chat the whole head is visible (`av`). Say the country and the look of the person in the description, or the program takes the look from the place. Never widen a close photo by painting around it: the joint can be seen. Look at every picture in full size first: hands, teeth, ears, letters in the background, and whether the place is really that place.
