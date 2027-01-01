# The pictures of the pages: three parts of the screenshots of the Google Play page (play-store/) and Google's own badges without their empty edge.
# Called by build.mjs --shots with page=folder for every language; badges: play-store/badges/<page>.png (from play.google.com/intl/en_us/badges).
import os, sys
from PIL import Image
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'); os.chdir(ROOT); os.makedirs('icons/shots', exist_ok=True)
CUT = {'filters': ('phone-6-filters', 480), 'fly': ('phone-3-flight', 240), 'chat': ('phone-4-chat', 0)}   # the file and the first line: 1080 x 1440 of 1080 x 1920
LESS = {'el', 'ja'}   # their longer messages would be cut at the lower edge: 64 empty rows above the first one are left out
total = 0
for a in sys.argv[1:]:
    page, store = a.split('=')
    for name, (f, y) in CUT.items():
        src = f'play-store/screens/{store}/{f}.jpg' if store else f'play-store/{f}.png'
        o = f'icons/shots/{page}-{name}.webp'
        im = Image.open(src).convert('RGB')
        if name == 'chat' and page in LESS:
            new = Image.new('RGB', (1080, 1440)); new.paste(im.crop((0, 0, 1080, 292)), (0, 0)); new.paste(im.crop((0, 356, 1080, 1504)), (0, 292)); im = new
        im.crop((0, y, 1080, y + 1440)).resize((660, 880), Image.LANCZOS).save(o, quality=80, method=6); total += os.path.getsize(o)
    b = Image.open(f'play-store/badges/{page}.png').convert('RGBA'); b = b.crop(b.getchannel('A').point(lambda v: 255 if v > 200 else 0).getbbox())
    o = f'icons/shots/{page}-play.webp'; b.resize((round(b.width * 168 / b.height), 168), Image.LANCZOS).save(o, quality=90, method=6, exact=False); total += os.path.getsize(o)
print('pictures', total // 1024, 'KB')
