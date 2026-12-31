# TikTok ad (22 s, 1080 x 1920, 60 frames per second, English)
Made from the app's own globe data, jet and logo; the music is made by `music.py` (no licence needed).
Texts stay inside x 130..920, y 260..1400, free of the TikTok tabs, buttons and caption (`ad.html#safe` shows these areas, `#play` plays it).

    node render.cjs stills 0,3,9 out/
    node render.cjs video 60 silent.mp4
    python3 -I music.py m.wav
    ffmpeg -i silent.mp4 -i m.wav -af "bass=g=-3.5:f=110,treble=g=3.5:f=4500,volume=-3dB,alimiter=limit=0.72:level=false:attack=3:release=60" -c:v copy -c:a aac -b:a 256k -movflags +faststart -t 22 flyntro-tiktok-ad.mp4

The video itself is not in the repository (40 MB).
