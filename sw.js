// Flyntro service worker: makes the app installable from Chrome and opens it quickly.
// Pages and files from this site: network first (always the newest version), cached copy only when offline. The libraries, the map and the fonts
// (lib/, fonts/) carry their version in the file name, so a copy never gets old: cache first. Other sites (Firebase, flags) are not touched here.
const CACHE = 'flyntro-20270101151816';
const SHELL = ['./', './index.html', './terms', './privacy', './manifest.webmanifest', './icons/icon-192.png', './icons/icon-512.png', './icons/favicon-32.png', './fonts/fonts.css', './fonts/dmsans-17-latin.woff2', './fonts/manrope-23-latin.woff2'];
self.addEventListener('install', e => { e.waitUntil(caches.open(CACHE).then(c => c.addAll(SHELL)).then(() => self.skipWaiting())); });
self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(keys => Promise.all(keys.filter(k => k !== CACHE && k !== 'flyntro-push').map(k => caches.delete(k)))).then(() => self.clients.claim()));
});
self.addEventListener('fetch', e => {
  const req = e.request, url = new URL(req.url);
  if (req.method !== 'GET' || url.origin !== self.location.origin || url.pathname.endsWith('/version.json') || url.pathname.startsWith('/__/')) return;   // (the version check goes straight to the network: no cache entry for every check)
  const key = req.mode === 'navigate' ? url.origin + url.pathname : req;   // (a page is kept once, without what follows the "?": links of emails and notifications differ every time and carry one-time codes)
  const get = o => fetch(req, o).then(res => { if (res.status === 200) { const copy = res.clone(); caches.open(CACHE).then(c => c.put(key, copy)).catch(() => {}); } return res; });
  if (/\/(lib|fonts)\//.test(url.pathname)) { e.respondWith(caches.match(req).then(r => r || get())); return; }
  e.respondWith(get({ cache: 'no-cache' }).catch(() =>   // always ask the server, so a new version shows up at once
    caches.match(key).then(r => r || (req.mode === 'navigate' ? caches.match('./index.html') : Response.error()))));   // (the start page only in place of a page, never in place of a picture or a data file)
});
// Safari (every browser on an iPhone) ends the notifications of a website after a few pushes that showed nothing: there a silent note is shown and closed at once
const SAFARI = /AppleWebKit/.test(navigator.userAgent) && !/Chrome|Chromium|Android/.test(navigator.userAgent);
async function quiet() {
  if (!SAFARI) return;
  await self.registration.showNotification('Flyntro', { tag: 'quiet', silent: true, icon: 'icons/icon-192.png' });
  (await self.registration.getNotifications({ tag: 'quiet' })).forEach(n => n.close());
}
// notifications while Flyntro is closed (sent by the photos Worker, encrypted for this browser only). Not shown while a Flyntro tab is in front.
self.addEventListener('push', e => {
  let d = {}; try { d = e.data ? e.data.json() : {}; } catch (x) {}
  if (d.t !== 'm' || !d.f) { e.waitUntil(quiet()); return; }
  e.waitUntil((async () => {
    const cs = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
    if (cs.some(c => c.visibilityState === 'visible')) return quiet();
    let muted = []; try { const r = await (await caches.open('flyntro-push')).match('./__muted'); if (r) muted = await r.json(); } catch (x) {}
    if (muted.includes('u_' + d.f)) return quiet();
    const name = String(d.n || 'Someone').slice(0, 40), text = String(d.x || '').slice(0, 120);
    return self.registration.showNotification(text ? name : 'Flyntro', { body: text || name + ' sent you a message', tag: 'c-' + d.f, renotify: true, icon: 'icons/icon-192.png', badge: 'icons/badge-96.png', data: { f: d.f } });
  })());
});
self.addEventListener('notificationclick', e => {
  e.notification.close();
  const f = (e.notification.data || {}).f || '', url = new URL('./?chat=' + encodeURIComponent(f), self.registration.scope).href;
  e.waitUntil(self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then(cs => {
    const home = new URL(self.registration.scope).pathname, c = cs.find(x => { const p = new URL(x.url).pathname; return p === home || p === home + 'index.html'; });   // (the app itself: a tab with the Terms or the password page cannot open a chat)
    if (c) { c.postMessage({ open: f }); return c.focus(); }
    return self.clients.openWindow(url);
  }));
});
