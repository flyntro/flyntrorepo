// the five pictures for Product Hunt (1270 x 760), made from the screenshots of the Google Play page.
// Run in the repository: NODE_PATH=$(npm root -g) node play-store/producthunt/make.cjs
const { chromium } = require('playwright'), fs = require('fs'), path = require('path');
const root = path.join(__dirname, '..', '..'), b64 = f => fs.readFileSync(path.join(root, f)).toString('base64');
const P = [
  ['phone-2-home.png', 'Meet people<br><i>worldwide.</i>', 'Tap FLY. Land somewhere new. Say hello.'],
  ['phone-3-flight.png', 'A jet over a<br><i>3D globe.</i>', 'Real day and night, real countries, real cities.'],
  ['phone-4-chat.png', 'Who it is stays<br><i>a surprise.</i>', 'You both search at the same moment. You see the person after you land, and then you chat.', 1],
  ['phone-5-profile.png', 'Only your city<br><i>is shown.</i>', 'Never your exact place. A blue tick shows verified profiles.', 1],
  ['phone-6-filters.png', 'You choose<br><i>the countries.</i>', 'All of them, only some, or all except some. And the age range.']];
(async () => {
  const b = await chromium.launch(), pg = await b.newPage({ viewport: { width: 1270, height: 760 } });
  const logo = fs.readFileSync(path.join(root, 'download.html'), 'utf8').match(/<svg width="0"[\s\S]*?<\/svg>/) || [''];
  const font = n => { const f = fs.readdirSync(path.join(root, 'fonts')).find(x => x.toLowerCase().startsWith(n) && /latin(?!-ext)/.test(x) && x.endsWith('.woff2')) || fs.readdirSync(path.join(root, 'fonts')).find(x => x.toLowerCase().startsWith(n) && x.endsWith('.woff2')); return f ? `url(data:font/woff2;base64,${b64('fonts/' + f)})` : 'local("sans-serif")'; };
  for (let i = 0; i < P.length; i++) {
    const [f, h, t, ai] = P[i];
    await pg.setContent(`<!doctype html><style>@font-face{font-family:M;font-weight:200 800;src:${font('manrope')}}@font-face{font-family:S;font-weight:300 700;src:${font('space')}}@font-face{font-family:D;font-weight:100 1000;src:${font('dm')}}
      *{box-sizing:border-box;margin:0}body{width:1270px;height:760px;overflow:hidden;color:#eaf4ff;background:radial-gradient(760px 620px at 78% 46%,#0e3566 0%,#071a35 48%,#030810 82%);font-family:D,sans-serif;position:relative}
      .l{position:absolute;left:84px;top:84px;height:44px}.t{position:absolute;left:84px;top:236px;width:600px}h1{font:700 70px/1.06 S,M,sans-serif;letter-spacing:-1.5px}h1 i{font-style:normal;background:linear-gradient(90deg,#33d6ff,#4c8dff);-webkit-background-clip:text;color:transparent}
      p{margin-top:28px;font-size:27px;line-height:1.45;color:#bcd2e4;max-width:520px}.a{position:absolute;left:84px;bottom:50px;font-size:15px;color:#7f93a8}
      .p{position:absolute;right:112px;top:44px;height:860px;border-radius:44px;border:7px solid #16263c;box-shadow:0 30px 90px #000a,0 0 0 1px #ffffff22}</style>
      <svg class="l" viewBox="0 -2232 14280 3024"><use href="#wmP"/></svg>${logo[0]}<div class="t"><h1>${h}</h1><p>${t}</p></div>${ai ? '<div class="a">The person in this picture is made with AI.</div>' : ''}<img class="p" src="data:image/png;base64,${b64('play-store/' + f)}">`);
    await pg.evaluate(() => document.fonts.ready); await pg.waitForTimeout(150); await pg.screenshot({ path: path.join(__dirname, `${i + 1}.png`) });
  }
  await b.close();
})();
