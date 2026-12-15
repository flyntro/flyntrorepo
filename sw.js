// Flyntro service worker: makes the app installable from Chrome and opens it quickly.
// Pages from this site: network first (always the newest version), cached copy only when offline.
// Other sites (Three.js, maps, Firebase, fonts) are not touched here.
const CACHE = 'flyntro-20261215074852';
const SHELL = ['./', './index.html', './terms', './privacy', './manifest.webmanifest', './icons/icon-192.png', './icons/icon-512.png', './icons/favicon-32.png'];
self.addEventListener('install', e => { e.waitUntil(caches.open(CACHE).then(c => c.addAll(SHELL)).then(() => self.skipWaiting())); });
self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(keys => Promise.all(keys.filter(k => k !== CACHE && k !== 'flyntro-push').map(k => caches.delete(k)))).then(() => self.clients.claim()));
});
self.addEventListener('fetch', e => {
  const req = e.request, url = new URL(req.url);
  if (req.method !== 'GET' || url.origin !== self.location.origin || url.pathname.endsWith('/version.json')) return;   // (the version check goes straight to the network: no cache entry for every check)
  e.respondWith(fetch(req, { cache: 'no-cache' }).then(   // always ask the server, so a new version shows up at once
   res => {
    if (res.ok) { const copy = res.clone(); caches.open(CACHE).then(c => c.put(req, copy)); }
    return res;
  }).catch(() => caches.match(req).then(r => r || caches.match('./index.html'))));
});
// notifications while Flyntro is closed (sent by the photos Worker, encrypted for this browser only). Not shown while a Flyntro tab is in front.
self.addEventListener('push', e => {
  let d = {}; try { d = e.data ? e.data.json() : {}; } catch (x) {}
  if (d.t !== 'm' || !d.f) return;
  e.waitUntil((async () => {
    const cs = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
    if (cs.some(c => c.visibilityState === 'visible')) return;
    let muted = []; try { const r = await (await caches.open('flyntro-push')).match('./__muted'); if (r) muted = await r.json(); } catch (x) {}
    if (muted.includes('u_' + d.f)) return;
    const name = String(d.n || 'Someone').slice(0, 40), text = String(d.x || '').slice(0, 120);
    return self.registration.showNotification(text ? name : 'Flyntro', { body: text || name + ' sent you a message', tag: 'c-' + d.f, renotify: true, icon: 'icons/icon-192.png', badge: 'icons/badge-96.png', data: { f: d.f } });
  })());
});
self.addEventListener('notificationclick', e => {
  e.notification.close();
  const f = (e.notification.data || {}).f || '', url = new URL('./?chat=' + encodeURIComponent(f), self.registration.scope).href;
  e.waitUntil(self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then(cs => {
    const c = cs.find(x => x.url.startsWith(self.registration.scope));
    if (c) { c.postMessage({ open: f }); return c.focus(); }
    return self.clients.openWindow(url);
  }));
});
