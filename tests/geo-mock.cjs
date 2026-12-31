// The e2e tests never call BigDataCloud or Open-Meteo (geocoding + time zone) from a server: BigDataCloud bans an address that uses its free
// client-side API that way (it banned the test machine on 2026-12-11) and Open-Meteo answers 429 when one address asks too often.
// These fixed answers stand in for those services.
const CITIES = [['Pristina', 'XK', 42.6629, 21.1655, 'Europe/Belgrade'], ['Gjilan', 'XK', 42.4635, 21.4694, 'Europe/Belgrade'], ['London', 'GB', 51.5072, -0.1276, 'Europe/London'], ['Tirana', 'AL', 41.3275, 19.8187, 'Europe/Tirane']];
const near = (la, lo) => CITIES.reduce((b, c) => Math.hypot(c[2] - la, c[3] - lo) < Math.hypot(b[2] - la, b[3] - lo) ? c : b);
const json = body => ({ status: 200, contentType: 'application/json', headers: { 'access-control-allow-origin': '*' }, body: JSON.stringify(body) });
module.exports = async function geoMock(ctx) {
  await ctx.route('https://api.bigdatacloud.net/**', route => {
    const u = new URL(route.request().url()), la = +u.searchParams.get('latitude'), lo = +u.searchParams.get('longitude'), c = near(la, lo);
    return route.fulfill(json({ latitude: la, longitude: lo, lookupSource: 'coordinates', city: c[0], locality: c[0], countryCode: c[1] }));
  });
  await ctx.route('https://geocoding-api.open-meteo.com/**', route => {
    const q = (new URL(route.request().url()).searchParams.get('name') || '').toLowerCase();
    return route.fulfill(json({ results: CITIES.filter(c => c[0].toLowerCase().startsWith(q)).map(c => ({ name: c[0], country_code: c[1], latitude: c[2], longitude: c[3], feature_code: 'PPLA' })) }));
  });
  // notifications (photos Worker /v1/push, /v1/n): recorded in ctx.pushCalls, never sent to the real Worker
  ctx.pushCalls = [];
  const pushRoute = route => { const r = route.request(); if (r.method() === 'OPTIONS') return route.fulfill({ status: 204, headers: { 'access-control-allow-origin': '*', 'access-control-allow-methods': 'GET, PUT, POST, DELETE', 'access-control-allow-headers': 'authorization, content-type, x-firebase-appcheck' } });
    let b = null; try { b = r.postDataJSON(); } catch (e) {} ctx.pushCalls.push({ url: r.url(), method: r.method(), body: b });
    return route.fulfill({ status: 200, headers: { 'access-control-allow-origin': '*', 'content-type': 'application/json' }, body: JSON.stringify(r.url().endsWith('/push/key') ? { key: 'BAAA' } : { ok: true, n: 0 }) }); };
  await ctx.route('https://photos.flyntro.com/v1/push**', pushRoute);
  await ctx.route('https://photos.flyntro.com/v1/n/**', pushRoute);
  // account emails (photos Worker /v1/mail): recorded in ctx.mailCalls; answers "fallback" so the app lets the Auth emulator send them as before
  ctx.mailCalls = [];
  await ctx.route('https://photos.flyntro.com/v1/mail', route => { const r = route.request(); if (r.method() === 'OPTIONS') return route.fulfill({ status: 204, headers: { 'access-control-allow-origin': '*', 'access-control-allow-methods': 'POST', 'access-control-allow-headers': 'authorization, content-type, x-firebase-appcheck' } });
    let b = null; try { b = r.postDataJSON(); } catch (e) {} ctx.mailCalls.push({ body: b, auth: !!r.headers().authorization });
    return route.fulfill({ status: 503, headers: { 'access-control-allow-origin': '*', 'content-type': 'application/json' }, body: JSON.stringify({ fallback: true }) }); });
  // Delete account (photos Worker DELETE /v1/me): counted in ctx.meCalls, answered with ctx.meStatus (anything but 200 = the account must stay)
  ctx.meCalls = 0; ctx.meStatus = 200;
  await ctx.route('https://photos.flyntro.com/v1/me', route => { if (route.request().method() === 'OPTIONS') return route.fulfill({ status: 204, headers: { 'access-control-allow-origin': '*', 'access-control-allow-methods': 'DELETE', 'access-control-allow-headers': 'authorization, content-type, x-firebase-appcheck' } });
    ctx.meCalls++; return route.fulfill({ status: ctx.meStatus, headers: { 'access-control-allow-origin': '*', 'content-type': 'application/json' }, body: '{}' }); });
  await ctx.route('https://api.open-meteo.com/**', route => {   // time zone of a city (zoneOf)
    const u = new URL(route.request().url()), la = +u.searchParams.get('latitude'), lo = +u.searchParams.get('longitude');
    return route.fulfill(json({ latitude: la, longitude: lo, timezone: near(la, lo)[4] }));
  });
};
// after a sign-up with email + password: the "1 hour to confirm" sheet shows (GOT IT opens after 10 s); the email is confirmed through the Auth emulator
module.exports.confirmMail = async function confirmMail(p) {
  // (a phone that already has an account shows the device gate instead of the sheet: no need to wait for the sheet then)
  const gate = () => p.evaluate(() => !document.getElementById('devGate').hidden).then(g => { if (g) throw Error('device gate'); });
  await p.waitForFunction(() => document.getElementById('graceSheet').classList.contains('open') || !document.getElementById('devGate').hidden, null, { timeout: 90000 }); await gate();
  const lockedAtFirst = await p.evaluate(() => document.getElementById('gOk').disabled);
  const uid = await p.evaluate(() => window.__fb.auth.currentUser.uid);
  const r = await fetch('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:update?key=fake-key', { method: 'POST', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: JSON.stringify({ localId: uid, emailVerified: true }) });
  if (!r.ok) throw Error('verify email ' + r.status);
  const t0 = Date.now();
  await p.waitForFunction(() => !document.getElementById('gOk').disabled || !document.getElementById('devGate').hidden, null, { timeout: 20000 }); await gate();
  const waited = Date.now() - t0;
  await p.click('#gOk');
  await p.evaluate(() => document.dispatchEvent(new Event('visibilitychange')));   // (the app checks the email again when it comes back to the screen)
  return { uid, lockedAtFirst, waited };
};
