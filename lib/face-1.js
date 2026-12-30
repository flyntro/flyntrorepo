// Is there exactly one clear face in a photo? Runs on this device, nothing is sent anywhere and nobody is recognised.
// The net is YuNet (OpenCV Zoo, face_detection_yunet_2023mar, MIT licence, see LICENSES.txt); face-yunet-2023mar.bin holds its weights in
// the order they are used here (without the eye/nose/mouth points). Android: data/FaceCheck.kt does the same steps with the same numbers.
let W = null;
const load = () => W || (W = fetch(new URL('face-yunet-2023mar.bin', import.meta.url)).then(r => { if (!r.ok) throw Error('face ' + r.status); return r.arrayBuffer(); }).then(b => new Float32Array(b)).catch(e => { W = null; throw e; }));
/** boxes of all faces: [{ s: score, x, y, w, h }] in parts of the picture. d = RGBA pixels, W0 x H0 */
export async function faces(d, W0, H0) {
  const wt = await load(); let at = 0; const take = n => wt.subarray(at, at += n);
  // the picture made smaller (every pixel is the average of the area under it) so that its longest side is 320; black up to a multiple of 32
  const k = Math.min(1, 320 / Math.max(W0, H0)), iw = Math.max(1, Math.round(W0 * k)), ih = Math.max(1, Math.round(H0 * k)), w = Math.ceil(iw / 32) * 32, h = Math.ceil(ih / 32) * 32;
  const inp = new Float32Array(3 * w * h);
  for (let y = 0; y < ih; y++) {
    const y0 = Math.floor(y * H0 / ih), y1 = Math.max(y0 + 1, Math.floor((y + 1) * H0 / ih));
    for (let x = 0; x < iw; x++) {
      const x0 = Math.floor(x * W0 / iw), x1 = Math.max(x0 + 1, Math.floor((x + 1) * W0 / iw)); let r = 0, g = 0, b = 0;
      for (let j = y0; j < y1; j++) for (let i = x0, p = (j * W0 + x0) * 4; i < x1; i++, p += 4) { r += d[p]; g += d[p + 1]; b += d[p + 2]; }
      const n = (y1 - y0) * (x1 - x0), o = y * w + x; inp[o] = b / n; inp[o + w * h] = g / n; inp[o + 2 * w * h] = r / n;   // (blue, green, red)
    }
  }
  const relu = t => { const a = t.a; for (let i = 0; i < a.length; i++) if (a[i] < 0) a[i] = 0; return t; };
  const first = () => {   // 3x3, every second pixel, 3 -> 16
    const K = take(16 * 27), B = take(16), W2 = w / 2, H2 = h / 2, a = new Float32Array(16 * W2 * H2);
    for (let c = 0; c < 16; c++) for (let y = 0; y < H2; y++) for (let x = 0; x < W2; x++) {
      let s = B[c];
      for (let i = 0; i < 3; i++) for (let v = 0; v < 3; v++) { const yy = 2 * y + v - 1; if (yy < 0 || yy >= h) continue; for (let u = 0; u < 3; u++) { const xx = 2 * x + u - 1; if (xx >= 0 && xx < w) s += K[c * 27 + i * 9 + v * 3 + u] * inp[(i * h + yy) * w + xx]; } }
      a[(c * H2 + y) * W2 + x] = s;
    }
    return relu({ a, c: 16, w: W2, h: H2 });
  };
  const unit = (t, co) => {   // 1x1 over all channels, then 3x3 in each channel
    const n = t.w * t.h, ci = t.c, K = take(co * ci), B = take(co), m = new Float32Array(co * n);
    for (let o = 0; o < co; o++) { const q = m.subarray(o * n, o * n + n); q.fill(B[o]); for (let i = 0; i < ci; i++) { const f = K[o * ci + i], s = t.a.subarray(i * n, i * n + n); for (let j = 0; j < n; j++) q[j] += f * s[j]; } }
    const D = take(co * 9), E = take(co), a = new Float32Array(co * n), cw = t.w, ch = t.h;
    for (let o = 0; o < co; o++) for (let v = 0; v < 3; v++) for (let u = 0; u < 3; u++) {
      const f = D[o * 9 + v * 3 + u], y0 = Math.max(0, 1 - v), y1 = Math.min(ch, ch + 1 - v), x0 = Math.max(0, 1 - u), x1 = Math.min(cw, cw + 1 - u), off = (v - 1) * cw + u - 1;
      for (let y = y0; y < y1; y++) { const l = o * n + y * cw; for (let x = l + x0, e = l + x1; x < e; x++) a[x] += f * m[x + off]; }
    }
    for (let o = 0; o < co; o++) for (let j = o * n; j < o * n + n; j++) a[j] += E[o];
    return { a, c: co, w: cw, h: ch };
  };
  const U = (t, co) => relu(unit(t, co));
  const pool = t => { const W2 = t.w / 2, H2 = t.h / 2, a = new Float32Array(t.c * W2 * H2); for (let c = 0, o = 0; c < t.c; c++) for (let y = 0; y < H2; y++) for (let x = 0; x < W2; x++, o++) { const p = (c * t.h + 2 * y) * t.w + 2 * x; a[o] = Math.max(t.a[p], t.a[p + 1], t.a[p + t.w], t.a[p + t.w + 1]); } return { a, c: t.c, w: W2, h: H2 }; };
  const upAdd = (t, s) => { const a = new Float32Array(t.a.length); for (let c = 0, o = 0; c < t.c; c++) for (let y = 0; y < t.h; y++) for (let x = 0; x < t.w; x++, o++) a[o] = t.a[o] + s.a[(c * s.h + (y >> 1)) * s.w + (x >> 1)]; return { a, c: t.c, w: t.w, h: t.h }; };
  let t = first(); t = pool(U(t, 16)); t = U(U(t, 16), 32); t = pool(U(U(t, 32), 64));
  const a8 = U(U(t, 64), 64), a16 = U(U(pool(a8), 64), 64), a32 = U(U(pool(a16), 64), 64);
  const f32 = U(a32, 64), f16 = U(upAdd(a16, f32), 64), f8 = U(upAdd(a8, f16), 64), L = [f8, f16, f32];
  const cls = L.map(x => unit(x, 1)), box = L.map(x => unit(x, 4)), obj = L.map(x => unit(x, 1)), sg = v => 1 / (1 + Math.exp(-v)), all = [];
  L.forEach((l, i) => { const st = 8 << i, n = l.w * l.h; for (let j = 0; j < n; j++) { const s = Math.sqrt(sg(cls[i].a[j]) * sg(obj[i].a[j])); if (s < 0.6) continue; const b = box[i].a, bw = Math.exp(b[2 * n + j]) * st, bh = Math.exp(b[3 * n + j]) * st; all.push({ s, x: ((j % l.w + b[j]) * st - bw / 2) / iw, y: ((Math.floor(j / l.w) + b[n + j]) * st - bh / 2) / ih, w: bw / iw, h: bh / ih }); } });
  all.sort((p, q) => q.s - p.s); const out = [];   // (the same face found several times counts once)
  for (const p of all) if (!out.some(q => { const x = Math.min(p.x + p.w, q.x + q.w) - Math.max(p.x, q.x), y = Math.min(p.y + p.h, q.y + q.h) - Math.max(p.y, q.y), i = x > 0 && y > 0 ? x * y : 0; return i / (p.w * p.h + q.w * q.h - i) > 0.3; })) out.push(p);
  return out;
}
/** '' = one clear face, 'none' = no clear face, 'many' = more people. Small faces far behind the person do not count. */
export function verdict(f, W0, H0) {
  const m = Math.max(W0, H0), size = p => p.w * W0 / m, big = f.filter(p => p.s >= 0.8 && size(p) >= 0.045).sort((p, q) => size(q) - size(p))[0];
  if (!big) return 'none';
  return f.some(p => p !== big && p.s >= 0.7 && size(p) >= 0.045 && size(p) >= size(big) / 2) ? 'many' : '';
}
