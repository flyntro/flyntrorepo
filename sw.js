// Flyntro service worker: makes the app installable from Chrome and opens it quickly.
// Pages from this site: network first (always the newest version), cached copy only when offline.
// Other sites (Three.js, maps, Firebase, fonts) are not touched here.
const CACHE = 'flyntro-20261211120149';
const SHELL = ['./', './index.html', './terms.html', './privacy.html', './manifest.webmanifest', './icons/icon-192.png', './icons/icon-512.png', './icons/favicon-32.png'];
self.addEventListener('install', e => { e.waitUntil(caches.open(CACHE).then(c => c.addAll(SHELL)).then(() => self.skipWaiting())); });
self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(keys => Promise.all(keys.filter(k => k !== CACHE).map(k => caches.delete(k)))).then(() => self.clients.claim()));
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
