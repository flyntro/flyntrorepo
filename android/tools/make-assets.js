// Builds the globe data the Android app ships with, using the exact same code as the web app (index.html):
//  land_sdf.bin   4096x2048 signed-distance land texture (1 byte per texel, north row first)
//  borders.bin    float32 xyz pairs (GL_LINES) of the country borders, a hair above the surface
//  countries.json name, label point, size, bbox and polygons (110m, for "which country is under the jet")
// Run from the repo root: node android/tools/make-assets.js   (needs Playwright + Chromium, as in the cloud container)
const { chromium } = require('playwright');
const fs = require('fs'), path = require('path');
const html = fs.readFileSync(path.join(__dirname, '../../index.html'), 'utf8');
const grab = (start, end) => { const i = html.indexOf(start); const j = html.indexOf(end, i); if (i < 0 || j < 0) throw Error('not found ' + start); return html.slice(i, j); };
const sdfSrc = grab('function sdfFromSegments', '\nfunction paintEarth');
const out = path.join(__dirname, '../app/src/main/assets');
(async () => {
  const b = await chromium.launch(); const p = await b.newPage();
  await p.goto('about:blank');
  await p.addScriptTag({ url: 'https://cdn.jsdelivr.net/npm/topojson-client@3' });
  const res = await p.evaluate(async (sdfSrc) => {
    eval(sdfSrc.replace('function sdfFromSegments', 'self.sdfFromSegments = function'));
    const D = Math.PI / 180;
    const topo = await (await fetch('https://cdn.jsdelivr.net/npm/world-atlas@2/countries-50m.json')).json();
    const topo110 = await (await fetch('https://cdn.jsdelivr.net/npm/world-atlas@2/countries-110m.json')).json();
    const feats = topojson.feature(topo, topo.objects.countries).features;
    const coast = topojson.mesh(topo, topo.objects.countries, (a, b) => a === b);
    const W = 4096, H = 2048, X = lng => (lng + 180) / 360 * W, Y = lat => (90 - lat) / 180 * H;
    const landPath = new Path2D();
    for (const f of feats) {
      if (!f.geometry) continue;
      const polys = f.geometry.type === 'Polygon' ? [f.geometry.coordinates] : f.geometry.coordinates;
      for (const poly of polys) for (const ring of poly) {
        let off = 0, prev = ring[0][0]; const pts = [];
        for (const q of ring) { const d = q[0] + off - prev; if (d > 180) off -= 360; else if (d < -180) off += 360; prev = q[0] + off; pts.push([prev, q[1]]); }
        if (Math.abs(pts[pts.length - 1][0] - pts[0][0]) > 180) { const pole = pts.reduce((a, q) => a + q[1], 0) < 0 ? -90 : 90; pts.push([pts[pts.length - 1][0], pole], [pts[0][0], pole]); }
        for (const shift of [-360, 0, 360]) { pts.forEach((q, i) => i ? landPath.lineTo(X(q[0] + shift), Y(q[1])) : landPath.moveTo(X(q[0] + shift), Y(q[1]))); landPath.closePath(); }
      }
    }
    const c = document.createElement('canvas'); c.width = W; c.height = H; const g = c.getContext('2d', { willReadFrequently: true });
    g.fillStyle = '#000'; g.fillRect(0, 0, W, H); g.fillStyle = '#fff'; g.fill(landPath, 'evenodd');
    const img = g.getImageData(0, 0, W, H).data, cov = new Uint8Array(W * H); for (let i = 0; i < cov.length; i++) cov[i] = img[i * 4];
    const sg = [];
    for (const line of coast.coordinates) for (let i = 1; i < line.length; i++) {
      const a = line[i - 1], b = line[i];
      if (Math.abs(a[0] - b[0]) > 180) continue; if (Math.abs(a[0]) > 179.99 && Math.abs(b[0]) > 179.99) continue; if (Math.abs(a[1]) > 89.99 && Math.abs(b[1]) > 89.99) continue;
      sg.push(X(a[0]), Y(a[1]), X(b[0]), Y(b[1]));
    }
    const sdf = sdfFromSegments(cov, W, H, new Float32Array(sg), 8);
    // borders
    const R_LINE = 1.00026, T_LINE = 0.5, segLen = (a, b) => { const cl = Math.cos((a[1] + b[1]) * 0.5 * D); return Math.hypot((a[0] - b[0]) * cl, a[1] - b[1]); };
    const mesh = topojson.mesh(topo, topo.objects.countries, (a, b) => a !== b), pts = [];
    for (const line of mesh.coordinates) for (let i = 1; i < line.length; i++) {
      const a = line[i - 1], b = line[i]; if (Math.abs(a[0] - b[0]) > 180) continue;
      const n = Math.max(1, Math.ceil(segLen(a, b) / T_LINE));
      for (let k = 0; k < n; k++) for (const t of [k / n, (k + 1) / n]) {
        const lng = a[0] + (b[0] - a[0]) * t, lat = a[1] + (b[1] - a[1]) * t, phi = (90 - lat) * D, th = (lng + 180) * D, sp = Math.sin(phi);
        pts.push(-R_LINE * sp * Math.cos(th), R_LINE * Math.cos(phi), R_LINE * sp * Math.sin(th));
      }
    }
    // countries (label metrics from 50m, exactly as the web app; polygons from 110m for countryAt)
    const polys110 = {}; for (const f of topojson.feature(topo110, topo110.objects.countries).features) if (f.geometry) polys110[f.properties.name] = f.geometry.type === 'Polygon' ? [f.geometry.coordinates] : f.geometry.coordinates;
    const round = v => Math.round(v * 1000) / 1000;
    const countries = [];
    for (const f of feats) {
      if (!f.geometry) continue;
      const polys = f.geometry.type === 'Polygon' ? [f.geometry.coordinates] : f.geometry.coordinates;
      const bbox = [180, 90, -180, -90];
      for (const poly of polys) for (const ring of poly) for (const [x, y] of ring) { if (x < bbox[0]) bbox[0] = x; if (x > bbox[2]) bbox[2] = x; if (y < bbox[1]) bbox[1] = y; if (y > bbox[3]) bbox[3] = y; }
      let big = polys[0][0]; for (const poly of polys) if (poly[0].length > big.length) big = poly[0];
      let bx0 = 1e9, bx1 = -1e9, by0 = 1e9, by1 = -1e9; for (const q of big) { if (q[0] < bx0) bx0 = q[0]; if (q[0] > bx1) bx1 = q[0]; if (q[1] < by0) by0 = q[1]; if (q[1] > by1) by1 = q[1]; }
      let ringW = big;
      if (bx1 - bx0 > 300) { ringW = big.map(q => [q[0] < 0 ? q[0] + 360 : q[0], q[1]]); bx0 = 1e9; bx1 = -1e9; for (const q of ringW) { if (q[0] < bx0) bx0 = q[0]; if (q[0] > bx1) bx1 = q[0]; } }
      let A = 0, cx = 0, cy = 0;
      for (let i = 0, j = ringW.length - 1; i < ringW.length; j = i++) { const cr = ringW[j][0] * ringW[i][1] - ringW[i][0] * ringW[j][1]; A += cr; cx += (ringW[j][0] + ringW[i][0]) * cr; cy += (ringW[j][1] + ringW[i][1]) * cr; }
      let lo, la;
      if (Math.abs(A) > 1e-9) { lo = cx / (3 * A); la = cy / (3 * A); } else { lo = 0; la = 0; for (const q of ringW) { lo += q[0]; la += q[1]; } lo /= ringW.length; la /= ringW.length; }
      if (lo > 180) lo -= 360;
      const name = f.properties.name || '';
      if (name === 'Russia') { lo -= 22; la = Math.min(la, 61); }
      const spanX = bx1 - bx0;
      const p110 = polys110[name] || polys;
      countries.push({ name, lat: round(la), lng: round(lo), area: Math.abs(A) * Math.cos(la * D), bw: spanX * Math.cos(la * D) * D * 0.72, bh: (by1 - by0) * D * 0.72,
        bbox: bbox.map(round), polys: p110.map(poly => poly.map(ring => ring.map(q => [round(q[0]), round(q[1])]))) });
    }
    return { sdf: Array.from(sdf), borders: Array.from(new Float32Array(pts)), countries };
  }, sdfSrc);
  fs.writeFileSync(path.join(out, 'land_sdf.bin.gz'), require('zlib').gzipSync(Buffer.from(Uint8Array.from(res.sdf)), { level: 9 }));
  fs.writeFileSync(path.join(out, 'borders.bin.gz'), require('zlib').gzipSync(Buffer.from(Float32Array.from(res.borders).buffer), { level: 9 }));
  fs.writeFileSync(path.join(out, 'countries.json'), JSON.stringify(res.countries));
  console.log('sdf', res.sdf.length, 'border floats', res.borders.length, 'countries', res.countries.length);
  await b.close();
})();
