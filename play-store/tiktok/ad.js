/* Flyntro TikTok ad (English): every frame is a pure function of the time (window.seek(t)), so render.cjs can make them one by one. */
import { THREE, V, R, $, $$, cl, mix, sm, out, back, ll, world } from './world.js';
const { ren, scene, cam, U, sun, cloudM, jet, jl, trail, arc, ANG, at, pt, PAIR, jetAt, rel, view, moon, wide, trailTo } = await world({ box: [-20, 120, 0, 66], near: (la, lo) => la > 0 && la < 62 && lo > -12 && lo < 118, from: [51.5, -.13], to: [13.756, 100.5] });
$('#mi').textContent = Math.round(ANG * 3958.8 / 10) * 10 + ''; $('#mi').textContent = (+$('#mi').textContent).toLocaleString('en-US');

const words = (q, t, t0, step = .09) => $$(q).forEach((e, i) => { const k = back((t - t0 - i * step) / .34); e.style.opacity = cl((t - t0 - i * step) / .1); e.style.transform = `translateY(${(1 - k) * 60}px) scale(${.8 + .2 * k})`; });
const show = (id, on, o = 1) => { const e = $(id); e.style.display = on && o > .001 ? '' : 'none'; e.style.opacity = o; };
window.DUR = 22;
window.three = { cam, ren, scene, jet, jl };   // for close looks: cam.setViewOffset(...)
window.jetInfo = () => { if (!jet.visible) return null; jet.updateMatrixWorld(); const q = (x, y, z) => { const v = V(x, y, z).applyMatrix4(jet.matrixWorld).project(cam); return [(v.x + 1) * 540, (1 - v.y) * 960]; }, c = jet.worldToLocal(cam.position.clone());
  return { nose: q(0, 0, .531), tail: q(0, 0, -.455), l: q(.6, -.04, -.2), r: q(-.6, -.04, -.2), top: q(0, .25, -.6), side: Math.atan2(-c.x, c.z) / R, up: Math.atan2(c.y, Math.hypot(c.x, c.z)) / R }; };
window.seek = t => {
  const seg = [2, 4, 6, 8, 10, 16, 18, 99].findIndex(x => t < x); U.uT.value = t; U.uFar.value = [1, 0, 0, 1, 0, 1, 1, 1][seg]; jet.visible = false; trail.m.visible = arc.m.visible = false; PAIR.forEach(p => p.r.m.visible = false);
  cloudM.visible = true; let shade = 1, dim = 0;
  if (seg === 0) {           // hook: the Earth and the button
    const w = wide(24 - t * 2, -8 + t * 14, 3.0 - .25 * sm(t / 2) - 1.1 * Math.pow(cl((t - 1.7) / .3), 2), 46, .02); sun.value.copy(w.n).multiplyScalar(-.25).addScaledVector(w.r, -.75).addScaledVector(w.up, .6).normalize(); shade = 1;
  } else if (seg === 1) {    // behind the jet, taking off over Europe. In all close shots the camera stays on the right side of the jet: it always flies from left to right
    const k = (t - 2) / 2, s = .11 + .15 * k, L = .02, j = jetAt(s, L, .26 * (1 - sm(k * 1.15)), .10 * (1 - k)), e = .8 * out(k * 1.5) + .2 * k;
    const az = mix(28, 18, sm(k)) * R, el = mix(27, 33, sm(k)) * R, d = mix(2.1, 3.95, e);   // it falls back quickly, but it goes around the jet slowly
    view(rel(j, L, -d * Math.cos(el) * Math.cos(az), d * Math.cos(el) * Math.sin(az), d * Math.sin(el)), rel(j, L, mix(.30, .45, e), 0, mix(.10, .16, e)), j.u, 52, .002);
    moon(j, .25, .55, .85); sun.value.copy(j.f).multiplyScalar(.9).addScaledVector(j.u, -.32).normalize(); trailTo(s, L, .07, 1);
  } else if (seg === 2) {    // in front of the jet, it comes closer and passes on the right
    const k = (t - 4) / 2, s = .56 + .13 * k, L = .02, j = jetAt(s, L, .20 * sm((k - .35) / .65), 0), e = mix(k, sm(k), .5);
    view(rel(j, L, mix(4.5, 1.5, e), mix(.95, 1.25, e), mix(1.15, .55, e)), rel(j, L, mix(-.2, -.05, e), 0, mix(-.12, .02, e)), j.u, 52, .002);
    moon(j, .45, .60, .75); sun.value.copy(j.f).multiplyScalar(-.85).addScaledVector(j.u, -.15).addScaledVector(j.r, -.3).normalize(); trailTo(s, L, .16, 1);
  } else if (seg === 3) {    // the whole way on the globe
    const k = (t - 6) / 2, s = mix(.10, ANG - .16, sm(k)), w = wide(mix(40, 25, k), mix(26, 92, sm(k)), mix(3.5, 2.75, k), 46, .16); sun.value.copy(w.n).multiplyScalar(-.1).addScaledVector(w.r, .85).addScaledVector(w.up, .5).normalize();
    jl.value.copy(w.n).multiplyScalar(.75).addScaledVector(w.r, .55).addScaledVector(w.up, .35).normalize(); const big = s2 => at(s2).multiplyScalar(1 + .15 * Math.sin(Math.PI * s2 / ANG)); arc.set(x => big(s * x), x => .25 + .75 * x * x, 26, 1); const j = jetAt(s, .17); jet.position.copy(big(s)); const tn = big(s + .01).sub(big(s)).normalize(), u = j.u.clone().addScaledVector(tn, -j.u.dot(tn)).normalize(); jet.quaternion.setFromRotationMatrix(new THREE.Matrix4().makeBasis(u.clone().cross(tn), u, tn));
  } else if (seg === 4) {    // landing in Bangkok
    const k = (t - 8) / 2, e = out(k * 1.05), s = ANG - .10 * Math.pow(1 - cl(k * 1.1), 2), L = .017, j = jetAt(s, L, .16 * (1 - sm(k * 1.4)), -.10 * (1 - sm(k * 1.2)) + .05 * sm((k - .45) / .3) * (1 - sm((k - .8) / .2))), a = mix(.30, .62, sm(k));
    view(rel(j, L, -4.3 * Math.cos(a), 4.3 * Math.sin(a), mix(4.7, 3.0, e)), rel(j, L, 0, 0, .42), j.u, 50, .002); moon(j, .25, .55, .85); sun.value.copy(j.f).multiplyScalar(.8).addScaledVector(j.u, -.45).normalize(); trailTo(s, L, .09 * (1 - cl(k * 1.2)) + .001, 1 - cl(k * 1.25));
  } else if (seg === 5) {    // chat
    const w = wide(12, 92 + (t - 10) * 2.4, 2.5, 46, -.1); sun.value.copy(w.n).multiplyScalar(-.2).addScaledVector(w.r, -.8).addScaledVector(w.up, .55).normalize(); dim = 1;
  } else if (seg === 6) {    // people everywhere
    const w = wide(18, -70 + (t - 16) * 62, 3.0 - (t - 16) * .12, 46, 0); sun.value.copy(w.n).multiplyScalar(-.2).addScaledVector(w.r, .8).addScaledVector(w.up, .55).normalize();
    PAIR.forEach(p => { const h = ((t - 16) * .62 + p.o) % 1.35; p.r.set(x => p.f(cl(mix(h - .35, h, x))), x => x, 22, h < 1.3 ? 1 : 0); }); shade = .55;
  } else {                   // end card
    const q = t - 18, w = wide(-8, 2 + q * 7, 2.6, 46, 1.57); sun.value.copy(w.n).multiplyScalar(.05).addScaledVector(w.r, -.75).addScaledVector(w.up, .55).normalize(); shade = .5;
    PAIR.forEach(p => { const h = (q * .4 + p.o) % 1.35; p.r.set(x => p.f(cl(mix(h - .35, h, x))), x => x, 18, .8); });
  }
  ren.render(scene, cam);
  $('#c').style.filter = dim ? `blur(${9 * sm((t - 10) * 4)}px) brightness(.62)` : ''; $('#c').style.transform = dim ? 'scale(1.04)' : '';
  $('#shade').style.opacity = shade;
  // hook: the words stand there from the very first frame, the button breathes, a finger taps it
  show('#s1', seg === 0); if (seg === 0) { const tap = cl((t - 1.42) / .1) * (1 - cl((t - 1.6) / .14)), b = .5 - .5 * Math.cos(t * Math.PI * 4), go = cl((t - 1.74) / .26);
    $$('#s1 .t i').forEach((e, i) => { const k = i < 2 ? 1 : out((t - .15) / .3) * .12 + .88; e.style.transform = `scale(${k})`; });
    $('#fly').style.transform = `scale(${1 + .035 * b - .09 * tap + 2.2 * go * go})`; $('#fly').style.opacity = 1 - go; $('#fly').style.boxShadow = `0 0 ${60 + 60 * b}px #3aa8ff${b > .5 ? 'dd' : 'bb'},0 24px 70px #0009`;
    $$('.ring').forEach((e, i) => { const k = (t + i * .5) % 1, z = 1 + k * .5; e.style.width = 600 * z + 'px'; e.style.height = 220 * z + 'px'; e.style.borderRadius = '400px'; e.style.opacity = (1 - k) * .6 * (1 - go); });
    const m = out((t - .85) / .6), d = $('#dot'); d.style.opacity = cl((t - .85) / .2) * (1 - cl((t - 1.75) / .12)); d.style.left = mix(860, 500, m) + 'px'; d.style.top = mix(1330, 935, m) + 'px'; d.style.transform = `scale(${1.15 - .3 * tap})`; }
  for (const [id, a, b] of [['#s2', 2, 4], ['#s3', 4, 6], ['#s4', 6, 8], ['#s5', 8, 10]]) { show(id, t >= a && t < b, 1 - cl((t - b + .12) / .12)); }
  words('#s2 i', t, 2.1, .16); words('#s3 i', t, 4.1, .16); words('#s4 i', t, 6.1, .25); words('#s5 i', t, 8.35, .12); { const k = back((t - 8.9) / .35); $('#pill').style.opacity = cl((t - 8.9) / .12); $('#pill').style.transform = `scale(${.7 + .3 * k})`; }
  show('#s6', seg === 5, 1 - cl((t - 15.85) / .15)); if (seg === 5) { words('#s6 i', t, 10.05, .12); const k = out((t - 10.05) / .55); $('#card').style.transform = `translateY(${(1 - k) * 500}px)`; $('#card').style.opacity = cl((t - 10.05) / .2);
    $$('.b').forEach(e => { const a = +e.dataset.t, z = +(e.dataset.e || 99), q = back((t - a) / .28); e.style.opacity = t >= a && t < z ? cl((t - a) / .08) : 0; e.style.transform = `scale(${.6 + .4 * q})`; }); $$('.ty u').forEach((e, i) => e.style.transform = `translateY(${-11 * Math.max(0, Math.sin(t * 11 - i * .9))}px)`); }
  show('#s7', seg === 6); if (seg === 6) $$('#s7 .w').forEach((e, i) => { const a = 16 + i * 2 / 3, on = t >= a && t < a + 2 / 3; e.style.display = on ? '' : 'none'; if (on) [...e.querySelectorAll('i')].forEach((w, j) => { const k = back((t - a - j * .07) / .26); w.style.opacity = cl((t - a - j * .07) / .07); w.style.transform = `translateY(${(1 - k) * 50}px) scale(${.8 + .2 * k})`; }); });
  show('#end', seg === 7); if (seg === 7) { const q = t - 18, pop = (e, a, y = 40) => { const k = back((q - a) / .4); e.style.opacity = cl((q - a) / .12); e.style.transform = `translateY(${(1 - k) * y}px) scale(${.85 + .15 * k})`; }; pop($('#end svg'), .02); words('#end i', t, 18.25, .16); pop($('#end .free'), .85); pop($('#badge'), 1); pop($('#end .url'), 1.3); if (q > 1.6) $('#badge').style.transform = `scale(${1 + .03 * Math.max(0, Math.sin((q - 1.6) * Math.PI * 2))})`; }
  const fl = [2, 4, 6, 8, 16, 18].reduce((m, a) => Math.max(m, t >= a ? (a === 2 ? .85 : a === 18 ? .6 : .38) * Math.pow(1 - cl((t - a) / (a === 2 ? .35 : .22)), 2) : 0), 0); $('#flash').style.opacity = Math.max(fl, .85 * Math.pow(cl((t - 1.86) / .14), 2) * (t < 2 ? 1 : 0));
};
if (location.hash === '#safe') $('#safe').style.display = 'block';
seek(0); window.ready = true;
if (location.hash === '#play') { const t0 = performance.now(); (function f() { seek(((performance.now() - t0) / 1000) % DUR); requestAnimationFrame(f); })(); }