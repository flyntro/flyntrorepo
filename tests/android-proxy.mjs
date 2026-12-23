// The internet for the Android test build ("emu", see tests/README.md): an HTTP proxy for the Android emulator.
//   node tests/android-proxy.mjs --ca     only makes the test certificate (before ./gradlew assembleEmu)
//   node tests/android-proxy.mjs          runs it on port 8899   (adb shell settings put global http_proxy 10.0.2.2:8899)
// The services Flyntro uses are answered here (BigDataCloud, Open-Meteo, time.now, the photos Worker: same answers as in the web e2e tests); every other
// address goes on to the real internet (through HTTPS_PROXY when it is set). GET http://127.0.0.1:8899/calls lists what was asked; /city?name=Tirana moves the phone.
import http from 'node:http'; import https from 'node:https'; import net from 'node:net'; import tls from 'node:tls'; import fs from 'node:fs'; import path from 'node:path';
import { execFileSync } from 'node:child_process'; import { randomBytes } from 'node:crypto'; import { fileURLToPath } from 'node:url';
const here = path.dirname(fileURLToPath(import.meta.url)), dir = path.join(here, '.android'), raw = path.join(here, '../android/app/src/emu/res/raw'), PORT = 8899;
const HOSTS = ['api.bigdatacloud.net', 'geocoding-api.open-meteo.com', 'api.open-meteo.com', 'time.now', 'photos.flyntro.com', 'cloudflare.com'];
const f = n => path.join(dir, n);
if (!fs.existsSync(f('site.crt'))) {
  fs.mkdirSync(dir, { recursive: true }); const o = (...a) => execFileSync('openssl', a, { stdio: 'ignore' });
  o('req', '-x509', '-newkey', 'rsa:2048', '-nodes', '-days', '3650', '-subj', '/CN=Flyntro test CA', '-addext', 'basicConstraints=critical,CA:TRUE', '-addext', 'keyUsage=critical,keyCertSign,cRLSign', '-keyout', f('ca.key'), '-out', f('ca.pem'));
  fs.writeFileSync(f('site.ext'), 'subjectAltName=' + HOSTS.map(h => 'DNS:' + h).join(',') + '\nextendedKeyUsage=serverAuth\n');
  o('req', '-newkey', 'rsa:2048', '-nodes', '-subj', '/CN=flyntro test', '-keyout', f('site.key'), '-out', f('site.csr'));
  o('x509', '-req', '-in', f('site.csr'), '-CA', f('ca.pem'), '-CAkey', f('ca.key'), '-CAcreateserial', '-days', '800', '-extfile', f('site.ext'), '-out', f('site.crt'));
}
const extra = process.env.ANDROID_EXTRA_CA && fs.existsSync(process.env.ANDROID_EXTRA_CA) ? fs.readFileSync(process.env.ANDROID_EXTRA_CA, 'utf8') : '';   // (a company or sandbox proxy with its own certificate)
fs.mkdirSync(raw, { recursive: true }); fs.writeFileSync(path.join(raw, 'test_ca.pem'), fs.readFileSync(f('ca.pem'), 'utf8').trim() + '\n' + extra);
if (process.argv.includes('--ca')) process.exit(0);

const CITIES = [['Pristina', 'XK', 42.6629, 21.1655, 'Europe/Belgrade', 'Kosovo'], ['Gjilan', 'XK', 42.4635, 21.4694, 'Europe/Belgrade', 'Kosovo'], ['London', 'GB', 51.5072, -0.1276, 'Europe/London', 'United Kingdom'], ['Tirana', 'AL', 41.3275, 19.8187, 'Europe/Tirane', 'Albania'], ['Tokyo', 'JP', 35.6895, 139.6917, 'Asia/Tokyo', 'Japan'], ['New York', 'US', 40.7143, -74.006, 'America/New_York', 'United States']];
const near = (la, lo) => CITIES.reduce((b, c) => Math.hypot(c[2] - la, c[3] - lo) < Math.hypot(b[2] - la, b[3] - lo) ? c : b);
let city = CITIES[0]; const calls = []; const store = new Map(), snaps = new Map(), V = new Map();
const uidOf = h => { try { return JSON.parse(Buffer.from((h || '').replace('Bearer ', '').split('.')[1], 'base64url')).user_id; } catch (e) { return null; } };
function answer(q, body, res) {
  const host = q.headers.host.split(':')[0], u = new URL(q.url, 'https://' + host), m = q.method, seg = u.pathname.split('/').filter(Boolean);
  calls.push(`${m} ${host}${u.pathname}${u.search}`); if (calls.length > 500) calls.shift();
  const send = (s, b, h = {}) => { res.writeHead(s, h); res.end(b); }, json = (s, o) => send(s, JSON.stringify(o), { 'content-type': 'application/json' });
  const la = u.searchParams.has('latitude') ? +u.searchParams.get('latitude') : null, lo = +u.searchParams.get('longitude');
  if (host === 'api.bigdatacloud.net') { const c = la == null || city.fixed ? city : near(la, lo); return json(200, { latitude: la ?? c[2], longitude: la == null ? c[3] : lo, lookupSource: la == null ? 'ipGeolocation' : 'coordinates', city: c[0], locality: c[0], countryName: c[5], countryCode: c[1] }); }
  if (host === 'geocoding-api.open-meteo.com') { const s = (u.searchParams.get('name') || '').toLowerCase(); return json(200, { results: CITIES.filter(c => c[0].toLowerCase().startsWith(s)).map(c => ({ name: c[0], country: c[5], country_code: c[1], latitude: c[2], longitude: c[3], feature_code: 'PPLA' })) }); }
  if (host === 'api.open-meteo.com') return json(200, { latitude: la, longitude: lo, timezone: near(la, lo)[4] });
  if (host === 'time.now') return json(200, { utc_datetime: new Date().toISOString().replace('Z', '+00:00') });
  if (host === 'cloudflare.com') return send(200, `ts=${Date.now() / 1000}\nloc=${city[1]}\n`, { 'content-type': 'text/plain' });
  // the photos Worker (photos-worker/worker.js): the same answers from memory
  const me = uidOf(q.headers.authorization); if (!me) return json(401, { error: 'sign in' });
  const list = uid => [0, 1, 2, 3].map(i => (store.get(uid + '/' + i) || {}).ver || 0);
  switch (seg[1]) {
    case 'push': case 'n': return json(200, seg[2] === 'key' ? { key: 'BAAA' } : { ok: true, n: 0 });
    case 'mail': return json(503, { fallback: true });
    case 's': {
      if (m === 'PUT') { const id = randomBytes(16).toString('hex'); snaps.set(id, { to: seg[2], secs: +u.searchParams.get('secs'), body, type: q.headers['content-type'] }); return json(200, { id }); }
      const x = snaps.get(seg[2]); if (m === 'DELETE') { snaps.delete(seg[2]); return json(200, {}); }
      if (!x || x.to !== me) return json(404, {}); snaps.delete(seg[2]); return send(200, x.body, { 'content-type': x.type, 'x-snap-secs': String(x.secs) });
    }
    case 'me': for (const k of [...store.keys()]) if (k.startsWith(me + '/')) store.delete(k); return json(200, {});
    case 'v': {
      const info = x => x ? { status: x.status, pose: x.pose, posed: x.posed, at: x.at, why: x.why || '', left: x.status === 'pose' ? Math.max(0, x.posed + 900000 - Date.now()) : 0 } : { status: 'none' }; const x = V.get(me);
      if (m === 'GET') return json(200, info(x)); if (m === 'POST') { const n = { pose: 5, posed: Date.now(), status: 'pose', at: Date.now() }; V.set(me, n); return json(200, info(n)); }
      if (m === 'PUT') { if (!x || x.status !== 'pose') return json(409, { error: 'Ask for a pose first' }); x.status = 'pending'; x.at = Date.now(); return json(200, info(x)); }
      V.delete(me); return json(200, { status: 'none' });
    }
    case 'p': {
      if (m === 'POST' && seg[2] === 'order') { const o = JSON.parse(body).order, old = [0, 1, 2, 3].map(i => store.get(me + '/' + i)); o.forEach((from, to) => old[from] ? store.set(me + '/' + to, old[from]) : store.delete(me + '/' + to)); return json(200, { pics: list(me) }); }
      if (m === 'PUT') { const ver = Date.now(); store.set(me + '/' + seg[2], { ver, body, type: q.headers['content-type'] }); return json(200, { ver }); }
      if (m === 'DELETE') { store.delete(me + '/' + seg[2]); return json(200, {}); }
      const x = store.get(seg[2] + '/' + seg[3]); return x ? send(200, x.body, { 'content-type': x.type, 'x-photo-ver': String(x.ver), 'cache-control': 'private, max-age=31536000, immutable' }) : json(404, {});
    }
  }
  return json(404, {});
}
const read = (q, res, go) => { const b = []; q.on('data', d => b.push(d)); q.on('end', () => { try { go(q, Buffer.concat(b), res); } catch (e) { console.error(e); res.writeHead(500); res.end(); } }); };
const site = https.createServer({ key: fs.readFileSync(f('site.key')), cert: fs.readFileSync(f('site.crt')) }, (q, res) => read(q, res, answer));
const proxy = http.createServer((q, res) => {
  if (q.url.startsWith('http://10.0.2.2:')) {   // the Firebase emulators on this computer (the phone sends plain http through the proxy too)
    const t = new URL(q.url), r = http.request({ host: '127.0.0.1', port: t.port, method: q.method, path: t.pathname + t.search, headers: q.headers }, a => { res.writeHead(a.statusCode, a.headers); a.pipe(res); });
    r.on('error', () => { res.statusCode = 502; res.end('{}'); }); q.pipe(r); return;
  }
  const u = new URL(q.url, 'http://x'); res.setHeader('content-type', 'application/json');
  if (u.pathname === '/calls') return res.end(JSON.stringify(calls)); if (u.pathname === '/clear') { calls.length = 0; return res.end('[]'); }
  if (u.pathname === '/city') { const c = CITIES.find(c => c[0] === u.searchParams.get('name')); if (c) { city = [...c]; city.fixed = true; } return res.end(JSON.stringify(city)); }
  if (u.pathname === '/photo') return read(q, res, (q, body, res) => { store.set(u.searchParams.get('key'), { ver: +u.searchParams.get('ver'), body, type: 'image/jpeg' }); res.end('{}'); });   // (a photo for a test person: key = <uid>/<slot>)
  res.statusCode = 404; res.end('{}');
});
proxy.on('connect', (q, sock, head) => {
  sock.on('error', () => {}); const [host, port] = q.url.split(':'); const ok = s => { s.on('error', () => sock.destroy()); sock.write('HTTP/1.1 200 OK\r\n\r\n'); if (head.length) s.write(head); s.pipe(sock); sock.pipe(s); };
  if (HOSTS.includes(host)) { const s = net.connect(site.address().port, '127.0.0.1', () => ok(s)); s.on('error', () => sock.destroy()); return; }
  if (host === '10.0.2.2') { const s = net.connect(+port, '127.0.0.1', () => ok(s)); s.on('error', () => sock.destroy()); return; }
  calls.push(`CONNECT ${host}`); const up = process.env.HTTPS_PROXY && new URL(process.env.HTTPS_PROXY);
  if (!up) { const s = net.connect(+port || 443, host, () => ok(s)); s.on('error', () => sock.destroy()); return; }
  const r = http.request({ host: up.hostname, port: up.port, method: 'CONNECT', path: q.url }); r.on('connect', (a, s) => a.statusCode === 200 ? ok(s) : sock.end(`HTTP/1.1 ${a.statusCode} no\r\n\r\n`)); r.on('error', () => sock.destroy()); r.end();
});
site.listen(0, '127.0.0.1', () => proxy.listen(PORT, '0.0.0.0', () => console.log('proxy on ' + PORT)));
