// Cloudflare Worker "flyntro-auth", routes flyntro.com/__/auth/* and www.flyntro.com/__/auth/* (deployed 2026-12-30)
// Firebase's own sign-in helper pages, served from our domain, so the Google window says flyntro.com instead of flyntro.firebaseapp.com
export default { async fetch(req) {
  const u = new URL(req.url);
  if (!u.pathname.startsWith('/__/auth/') || !['GET','HEAD','POST'].includes(req.method)) return new Response('not found', { status: 404 });
  const h = new Headers(); for (const k of ['accept','accept-language','content-type','user-agent']) { const v = req.headers.get(k); if (v) h.set(k, v); }
  const r = await fetch('https://flyntro.firebaseapp.com' + u.pathname + u.search, { method: req.method, headers: h, body: req.method === 'POST' ? req.body : undefined, redirect: 'manual' });
  const o = new Headers(); for (const k of ['content-type','cache-control','location','etag','last-modified']) { const v = r.headers.get(k); if (v) o.set(k, v); }
  o.set('x-content-type-options', 'nosniff'); o.set('referrer-policy', 'strict-origin-when-cross-origin'); o.set('content-security-policy', "frame-ancestors 'self' https://flyntro.com https://www.flyntro.com");
  return new Response(r.body, { status: r.status, headers: o });
} };
