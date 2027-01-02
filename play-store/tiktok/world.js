/* The world of the Flyntro TikTok ads: the Earth of the app with borders, city lights, clouds and stars, the real Flyntro jet,
   glowing lines, and small helpers for moving pictures. Used by ad.js (English, no speech) and talk.js (the ads with a voice).
   world({ box: [west, east, south, north] of the sharp map, near: (lat, lon) => true where cities get more lights, more: [[lat, lon, size]] cities to add, from, to: [lat, lon] of the flight,
           alpha: true = the picture can be made see-through (jet on its own layer) }) */
import * as THREE from '/lib/three-0.160.0.min.js';
export { THREE };
export const V = (x, y, z) => new THREE.Vector3(x, y, z), R = Math.PI / 180, $ = q => document.querySelector(q), $$ = q => [...document.querySelectorAll(q)];
export const cl = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x)), mix = (a, b, k) => a + (b - a) * k, sm = x => { x = cl(x); return x * x * (3 - 2 * x); }, out = x => 1 - Math.pow(1 - cl(x), 4);
export const back = x => { x = cl(x); return 1 + 2.2 * Math.pow(x - 1, 3) + 1.2 * Math.pow(x - 1, 2); };
export const ll = (la, lo, r = 1) => V(r * Math.cos(la * R) * Math.cos(lo * R), r * Math.sin(la * R), -r * Math.cos(la * R) * Math.sin(lo * R));

export async function world({ box, near, from, to, more = [], alpha = false }) {
  let sd = 7; const rnd = () => (sd = (sd * 16807) % 2147483647) / 2147483647, gs = () => Math.sqrt(-2 * Math.log(rnd() + 1e-9)) * Math.cos(6.2832 * rnd());
  const [html, down, w50, J, jb] = await Promise.all([fetch('/index.html').then(r => r.text()), fetch('/landing/earth.js').then(r => r.text()), fetch('/lib/countries-50m-2.0.2.json').then(r => r.json()),
    fetch('/jet/flyntro-jet.json').then(r => r.json()), fetch('/jet/flyntro-jet.bin').then(r => r.arrayBuffer())]);
  await new Promise(r => { const s = document.createElement('script'); s.src = '/lib/topojson-client-3.1.0.min.js'; s.onload = r; document.head.append(s); });
  $('#defs').innerHTML = html.match(/<defs><linearGradient id="lgF"[\s\S]*?<\/defs>/)[0];
  await Promise.all(['800 100px Manrope', '700 60px Manrope', '600 40px "DM Sans"', '500 40px "DM Sans"', '400 40px "DM Sans"'].map(f => document.fonts.load(f, 'AaYy1')));

  const ren = new THREE.WebGLRenderer({ canvas: $('#c'), antialias: true, preserveDrawingBuffer: true, alpha }); const PR = +(new URLSearchParams(location.search).get('ss') || 1); ren.setPixelRatio(PR);   /* ?ss=2: twice the pixels, calm edges */ ren.setSize(1080, 1920, false); ren.setClearColor(0x02060f);
  ren.outputColorSpace = THREE.LinearSRGBColorSpace;
  const scene = new THREE.Scene(), cam = new THREE.PerspectiveCamera(50, 1080 / 1920, .005, 60);

  /* ---- Earth: a map for the whole globe + a sharper one for the route ---- */
  const land = topojson.feature(w50, w50.objects.countries);
  function map(lo0, lo1, la0, la1, W) {
    const k = W / (lo1 - lo0), H = Math.round((la1 - la0) * k), c = document.createElement('canvas'); c.width = W; c.height = H; const g = c.getContext('2d', { willReadFrequently: true });
    g.fillStyle = '#000'; g.fillRect(0, 0, W, H); g.fillStyle = '#fff'; g.beginPath();
    for (const f of land.features) { const P = f.geometry.type === 'Polygon' ? [f.geometry.coordinates] : f.geometry.coordinates;
      for (const p of P) for (const r of p) { let prev = null, off = 0; r.forEach(([x, y], i) => { if (prev != null) { if (x - prev > 180) off -= 360; else if (prev - x > 180) off += 360; } prev = x; const X = (x + off - lo0) * k, Y = (la1 - y) * k; i ? g.lineTo(X, Y) : g.moveTo(X, Y); }); g.closePath(); } }
    g.fill('evenodd'); return c;
  }
  const world = map(-180, 180, -90, 90, 4096), reg = map(...box, Math.min(8192, Math.floor(8192 * (box[1] - box[0]) / (box[3] - box[2]) / 64) * 64));
  const tex = c => { const t = new THREE.CanvasTexture(c); t.format = THREE.RedFormat; t.colorSpace = THREE.NoColorSpace; t.anisotropy = 8; t.generateMipmaps = true; t.minFilter = THREE.LinearMipmapLinearFilter; return t; };
  const wd = world.getContext('2d').getImageData(0, 0, 4096, 2048).data, isLand = (la, lo) => wd[(Math.min(2047, Math.max(0, ((90 - la) / 180 * 2048) | 0)) * 4096 + ((((lo + 540) % 360) / 360 * 4096) | 0)) * 4] > 128;
  /* soft clouds */
  function clouds() {
    const W = 1024, H = 512, d = new Uint8Array(W * H * 4), G = {}; const h = (x, y, p, o) => { const k = o + ':' + ((x % p) + p) % p + ':' + y % (p / 2); return G[k] ??= rnd(); };   // goes on without a cut at every side (else: a straight edge along the equator)
    const n = (x, y, p, o) => { const a = Math.floor(x), b = Math.floor(y), u = sm(x - a), v = sm(y - b); return mix(mix(h(a, b, p, o), h(a + 1, b, p, o), u), mix(h(a, b + 1, p, o), h(a + 1, b + 1, p, o), u), v); };
    for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) { let s = 0, a = .5; for (let o = 0, p = 12; o < 5; o++, p *= 2) { s += a * n(x / W * p, y / W * p, p, o); a *= .55; } const q = cl((s - .5) * 3.4); d.set([q * 255, 0, 0, 255], (y * W + x) * 4); }
    for (let i = 0; i < 372; i++) rnd();   // as many random numbers as before that change: the city lights of the finished ads stay where they were
    const t = new THREE.DataTexture(d, W, H); t.wrapS = t.wrapT = THREE.RepeatWrapping; t.minFilter = THREE.LinearMipmapLinearFilter; t.magFilter = THREE.LinearFilter; t.generateMipmaps = true; t.anisotropy = 8; t.needsUpdate = true; return t;
  }
  const cloudT = clouds(), sun = { value: V(0, 1, 0) }, U = { uW: { value: tex(world) }, uR: { value: tex(reg) }, uC: { value: cloudT }, uSun: sun, uT: { value: 0 }, uFar: { value: 0 }, uWarm: { value: 0 }, uPR: { value: PR } };
  const earth = new THREE.Mesh(new THREE.SphereGeometry(1, 384, 256), new THREE.ShaderMaterial({ uniforms: U,
    vertexShader: 'varying vec3 p;void main(){p=position;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}',
    fragmentShader: `uniform sampler2D uW,uR,uC;uniform vec3 uSun;uniform float uT,uFar,uWarm;varying vec3 p;
    void main(){vec3 n=normalize(p);float la=asin(n.y)*57.29578,lo=atan(-n.z,n.x)*57.29578;
     vec2 w=vec2(lo/360.+.5,la/180.+.5);vec2 q=vec2((lo-(${box[0]}.))/${box[1] - box[0]}.,(la-(${box[2]}.))/${box[3] - box[2]}.);
     float L=textureLod(uW,w,0.).r;if(q.x>.002&&q.x<.998&&q.y>.002&&q.y<.998)L=texture2D(uR,q).r;
     vec3 v=normalize(cameraPosition-p);float nv=max(dot(n,v),0.),d=dot(n,uSun),day=smoothstep(-.12,.55,d);
     vec3 oc=mix(vec3(.018,.070,.185),vec3(.05,.25,.52),day),ld=mix(vec3(.030,.052,.088),vec3(.16,.24,.29),day);
     vec3 c=mix(oc,ld,L);
     c+=(1.-L)*vec3(.35,.6,.9)*pow(max(dot(reflect(-uSun,n),v),0.),24.)*.35;
     c+=vec3(.95,.42,.22)*exp(-pow((d+.02)*9.,2.))*.10;
     float fr=pow(1.-nv,3.),mu=max(dot(-v,uSun),0.),wm=uWarm*pow(mu,6.);c+=mix(mix(vec3(.05,.22,.55),vec3(.22,.55,.95),day),mix(vec3(.62,.20,.09),vec3(1.,.52,.18),pow(mu,30.)),wm)*fr*.95;
     c+=uWarm*vec3(1.,.48,.16)*exp(-pow((d+.02)*7.,2.))*.10*(.3+.7*mu);
     gl_FragColor=vec4(c,1.);}` })); scene.add(earth);
  const cloudM = new THREE.Mesh(new THREE.SphereGeometry(1.0055, 256, 160), new THREE.ShaderMaterial({ uniforms: U, transparent: true, depthWrite: false,
    vertexShader: 'varying vec3 p;void main(){p=position;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}',
    fragmentShader: `uniform sampler2D uC;uniform vec3 uSun;uniform float uT,uFar;varying vec3 p;void main(){vec3 n=normalize(p);vec2 w=vec2(atan(-n.z,n.x)/6.28318+.5,asin(n.y)/6.28318);
     float a=textureLod(uC,w*2.+vec2(uT*.0012,0.),0.).r,b=textureLod(uC,w*9.+vec2(.3,.1),0.).r;float k=a*mix(b*1.5,.75,uFar)*smoothstep(.35,.75,length(n.xz));float d=smoothstep(-.12,.5,dot(n,uSun));
     gl_FragColor=vec4(mix(vec3(.30,.43,.66),vec3(.92,.96,1.),d),k*mix(.30,.55,d)*mix(1.,.6,uFar));}` })); cloudM.renderOrder = 3; scene.add(cloudM);
  scene.add(new THREE.Mesh(new THREE.SphereGeometry(1.32, 128, 96), new THREE.ShaderMaterial({ side: THREE.BackSide, transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, uniforms: U,
    vertexShader: 'varying vec3 p;void main(){p=position;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}',
    fragmentShader: `uniform vec3 uSun;uniform float uWarm;varying vec3 p;void main(){vec3 o=cameraPosition,d=normalize(p-o);float b=-dot(o,d);vec3 c=o+d*max(b,0.);float h=length(c)-1.;float a=exp(-max(h,0.)*34.)*exp(min(b,0.)*5.);
     float s=smoothstep(-.35,.7,dot(normalize(c),uSun));vec3 k=mix(vec3(.10,.36,.95),vec3(.45,.80,1.),s);float mu=max(dot(d,uSun),0.),wm=uWarm*pow(mu,5.);vec3 g=mix(vec3(.55,.16,.10),vec3(1.,.50,.16),pow(mu,26.));
     vec3 w=vec3(1.,.90,.70)*(smoothstep(.99962,.99982,mu)*1.6+pow(mu,1500.)*.55)+vec3(1.,.55,.20)*pow(mu,160.)*.38*exp(-max(h,0.)*26.);
     gl_FragColor=vec4(mix(k*(.55+.75*s),g*(.72+.5*pow(mu,40.)),wm)*a*smoothstep(.14,.09,h)+w*uWarm*exp(min(b,0.)*5.)*smoothstep(.31,.22,h),1.);}` })));

  /* ---- borders and coasts: ribbons with the same width on the screen ---- */
  { const P = [], Q = [], S = [], C = [], I = []; let n = 0; const add = (m, col) => { for (const l of m.coordinates) for (let i = 1; i < l.length; i++) { const a = ll(l[i - 1][1], l[i - 1][0], 1.0006), b = ll(l[i][1], l[i][0], 1.0006); if (a.distanceTo(b) > .3) continue;
      for (const [e, s] of [[0, -1], [0, 1], [1, -1], [1, 1]]) { P.push(...a.toArray()); Q.push(...b.toArray()); S.push(e, s); C.push(col); } I.push(n, n + 1, n + 2, n + 1, n + 3, n + 2); n += 4; } };
    add(topojson.mesh(w50, w50.objects.countries, (a, b) => a !== b), 0); add(topojson.mesh(w50, w50.objects.countries, (a, b) => a === b), 1);
    const g = new THREE.BufferGeometry(); g.setAttribute('position', new THREE.Float32BufferAttribute(P, 3)); g.setAttribute('q', new THREE.Float32BufferAttribute(Q, 3)); g.setAttribute('s', new THREE.Float32BufferAttribute(S, 2)); g.setAttribute('k', new THREE.Float32BufferAttribute(C, 1)); g.setIndex(I);
    const m = new THREE.Mesh(g, new THREE.ShaderMaterial({ transparent: true, depthWrite: false, side: THREE.DoubleSide, uniforms: U,
      vertexShader: `attribute vec3 q;attribute vec2 s;attribute float k;varying float vk,vf,vs;uniform float uFar;void main(){vec4 a=projectionMatrix*modelViewMatrix*vec4(position,1.),b=projectionMatrix*modelViewMatrix*vec4(q,1.);
        vec3 w=mix(position,q,s.x);vk=k;vs=s.y;vf=dot(normalize(w),normalize(cameraPosition-w));if(a.w<.006||b.w<.006){gl_Position=vec4(2.,2.,2.,1.);return;}
        vec2 d=(b.xy/b.w-a.xy/a.w)*vec2(1080.,1920.);d=length(d)>1e-6?normalize(d):vec2(1.,0.);vec4 c=s.x<.5?a:b;float r=mix(2.1,1.5,uFar);c.xy+=(vec2(-d.y,d.x)*s.y*r+d*(s.x-.5)*r)*2./vec2(1080.,1920.)*c.w;gl_Position=c;}`,
      fragmentShader: 'varying float vk,vf,vs;void main(){float a=smoothstep(.0,.25,vf)*(1.-abs(vs)*abs(vs)*.6);gl_FragColor=vec4(mix(vec3(.62,.80,.95),vec3(.25,.78,1.),vk),a*mix(.42,.62,vk));}' })); m.frustumCulled = false; m.renderOrder = 1; scene.add(m); }

  /* ---- city lights ---- */
  { const A = JSON.parse('[' + down.match(/const CITY = \[([^\]]*)\]/)[1] + ']'), P = [], Z = []; const put = (la, lo, z) => { if (!isLand(la, lo)) return; P.push(...ll(la, lo, 1.0009).toArray()); Z.push(z); };
    const seen = [];
    for (let i = 0; i < A.length; i += 2) { const la = A[i], lo = A[i + 1], big = i < 160 ? 1 : .55, k = 1 / Math.cos(la * R); if (seen.some(q => Math.hypot(q[0] - la, (q[1] - lo) / k) < 1.1)) continue; seen.push([la, lo]);
      const m = near(la, lo) ? 5 : 1, arms = [...Array(7)].map(() => rnd() * 6.2832);
      P.push(...ll(la, lo, 1.0009).toArray()); Z.push(big * 1.5);
      for (let j = 0; j < 130 * big * m; j++) put(la + gs() * .36 * big, lo + gs() * .36 * big * k, .16 + Math.pow(rnd(), 3) * .7);
      for (let j = 0; j < 90 * big * m; j++) { const w = arms[j % 7] + .25 * Math.sin(j), d = Math.pow(rnd(), 1.4) * 2.4 * big; put(la + d * Math.sin(w) + gs() * .035, lo + (d * Math.cos(w) + gs() * .035) * k, .12 + rnd() * .3); }   // roads out of the city
      for (let j = 0; j < 40 * m; j++) put(la + gs() * 3.2, lo + gs() * 3.2 * k, .1 + Math.pow(rnd(), 4) * .5); }
    /* more: [lat, lon, size] = cities of the story that are small or missing in the list */
    for (const [la, lo, big] of more) { const k = 1 / Math.cos(la * R), arms = [...Array(9)].map(() => rnd() * 6.2832); P.push(...ll(la, lo, 1.0009).toArray()); Z.push(1.5 * Math.min(1, big)); for (let j = 0; j < 700 * big; j++) put(la + gs() * .30 * big, lo + gs() * .30 * big * k, .16 + Math.pow(rnd(), 3) * .7);
      for (let j = 0; j < 500 * big; j++) { const w = arms[j % 9] + .25 * Math.sin(j), d = Math.pow(rnd(), 1.4) * 2.4 * big; put(la + d * Math.sin(w) + gs() * .035, lo + (d * Math.cos(w) + gs() * .035) * k, .12 + rnd() * .3); } }
    const g = new THREE.BufferGeometry(); g.setAttribute('position', new THREE.Float32BufferAttribute(P, 3)); g.setAttribute('z', new THREE.Float32BufferAttribute(Z, 1));
    const m = new THREE.Points(g, new THREE.ShaderMaterial({ transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, uniforms: U,
      vertexShader: 'attribute float z;uniform vec3 uSun;uniform float uFar,uPR;varying float a;void main(){vec4 v=modelViewMatrix*vec4(position,1.);gl_Position=projectionMatrix*v;float px=z*mix(.0042,.0066,uFar)*2059./-v.z;gl_PointSize=clamp(px,1.5,42.)*uPR;vec3 n=normalize(position);a=min(1.,px/1.5)*(.35+.65*min(z,1.))*smoothstep(.0,.2,dot(n,normalize(cameraPosition-position)))*(1.-.9*smoothstep(-.05,.3,dot(n,uSun)))*mix(.62,1.,uFar);}',
      fragmentShader: 'varying float a;void main(){float d=length(gl_PointCoord-.5)*2.;float k=exp(-d*d*5.)-.0067;gl_FragColor=vec4(vec3(1.,.70,.30)*k*a*1.15+vec3(1.,.9,.7)*pow(k,6.)*a*.7,1.);}' })); m.frustumCulled = false; m.renderOrder = 2; scene.add(m); }
  /* ---- stars ---- */
  { const P = [], Z = []; for (let i = 0; i < 2600; i++) { P.push(...V(gs(), gs(), gs()).normalize().multiplyScalar(30).toArray()); Z.push(1.3 + Math.pow(rnd(), 5) * 5); }
    const g = new THREE.BufferGeometry(); g.setAttribute('position', new THREE.Float32BufferAttribute(P, 3)); g.setAttribute('z', new THREE.Float32BufferAttribute(Z, 1));
    const m = new THREE.Points(g, new THREE.ShaderMaterial({ transparent: true, depthWrite: false, vertexShader: 'attribute float z;void main(){gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);gl_PointSize=(z+1.)*'+PR.toFixed(1)+';}', fragmentShader: 'void main(){float d=length(gl_PointCoord-.5)*2.;gl_FragColor=vec4(.8,.9,1.,(1.-d)*.8);}' })); m.renderOrder = -1; m.frustumCulled = false; scene.add(m); }

  /* ---- the real Flyntro jet ---- */
  const jet = new THREE.Group(), jl = { value: V(0, 1, 0) }, jlc = { value: V(1, .97, .93) }, jla = { value: V(1, 1, 1) }; scene.add(jet); let JL = 1;
  { const dv = new DataView(jb), nv = dv.getUint32(4, true), ni = dv.getUint32(8, true), p4 = x => (x + 3) & ~3; let o = 12; const pos = new Float32Array(jb, o, nv * 3); o += nv * 12; const nor = new Int8Array(jb, o, nv * 3); o += p4(nv * 3); const mid = new Uint8Array(jb, o, nv); o += p4(nv);
    const g = new THREE.BufferGeometry(); g.setAttribute('position', new THREE.BufferAttribute(pos, 3)); g.setAttribute('normal', new THREE.BufferAttribute(nor, 3, true)); g.setAttribute('matId', new THREE.BufferAttribute(mid, 1)); g.setIndex(new THREE.BufferAttribute(J.index32 ? new Uint32Array(jb, o, ni) : new Uint16Array(jb, o, ni), 1));
    g.computeBoundingBox(); JL = g.boundingBox.max.z - g.boundingBox.min.z; window.__box = g.boundingBox;
    const mc = new Float32Array(72), ms = new Float32Array(72), mp = new Float32Array(72); J.mats.forEach((m, i) => { mc.set(m.slice(0, 3), i * 3); ms.set(m.slice(3, 6), i * 3); mp.set([m[6], m[7], m[8]], i * 3); });
    const src = n => html.match(new RegExp('const ' + n + ' = `([\\s\\S]*?)`;'))[1];
    /* only for the ad: moon light from a fixed side, blue light of the sky from above, dark below, the wing darker next to the body (so wing and tail do not melt together) */
    const swap = (t, a, b) => { if (t.split(a).length < 2) throw Error('JET_FS changed: ' + a); return t.replaceAll(a, b); };
    let fs = swap(src('JET_FS'), 'vec3 c = col * (0.8 + 1.6 * nl) / 3.14159265;', `float hy = dot(N, normalize(vW)) * .5 + .5, wx = abs(vM.x);
    float zw = smoothstep(-.34, -.20, vM.z) * (1. - smoothstep(.08, .20, vM.z)), ao = mix(1., wx < .079 ? mix(.62, 1., smoothstep(-.07, .015, vM.y)) : mix(mix(.55, 1., smoothstep(.07, .36, wx)), 1., smoothstep(-.045, -.025, vM.y)), zw);
    vec3 c = col * (mix(vec3(.26, .27, .38), vec3(.60, .72, .96), hy) * uLA + 1.95 * nl * uLC) * ao / 3.14159265;
    c += vec3(.10, .26, .62) * pow(1. - max(dot(N, V), 0.), 3.) * .30 * hy;`);
    /* windows that are only on one side: painted with 0 on the other side instead of leaving the loop (fwidth needs its neighbour; else there is a dotted line along the top of the body) */
    fs = swap(fs, 'if ((sd > 0.5 && vM.x < 0.0) || (sd < -0.5 && vM.x > 0.0)) continue;', 'float on = (sd > 0.5 && vM.x < 0.0) || (sd < -0.5 && vM.x > 0.0) ? 0.0 : 1.0;');
    fs = swap(fs, 'm * 0.9); continue;', 'm * 0.9 * on); continue;'); fs = swap(fs, 'float m = 1.0 - smoothstep(-aa, aa, d);', 'float m = on * (1.0 - smoothstep(-aa, aa, d));');
    const F = a => ({ value: new Float32Array(a) }); jet.add(new THREE.Mesh(g, new THREE.ShaderMaterial({ side: THREE.DoubleSide /* the triangles of the model do not all face outwards: with one side only the jet is drawn inside out (as Android: no culling) */, vertexShader: src('JET_VS'), fragmentShader: 'uniform vec3 uLC, uLA;\n' + fs, uniforms: { uLC: jlc, uLA: jla, uMatC: { value: mc }, uMatS: { value: ms }, uMatP: { value: mp }, uLight: jl, uQ: F(J.quad), uQR: F(J.quadR), uQT: F(J.quadT), uNQ: { value: J.nQuad }, uS: F(J.seg), uSW: F(J.segW), uSC: F(J.segC), uNS: { value: J.nSeg }, uSeam: { value: new THREE.Vector2(...J.seam) }, uPost: { value: J.post } } }))); }

  /* ---- glowing lines in the sky (contrail, routes) ---- */
  /* n pieces, and with glow a round end at both sides (the first and the last piece): without it the light stops with a straight cut */
  class Rib { constructor(n, col, w, glow) { this.n = n; this.w = w; this.glow = glow; const g = this.g = new THREE.BufferGeometry(), N = n + 3; this.p = new Float32Array(N * 6); this.a = new Float32Array(N * 6); const I = [];
      for (let i = 0; i < N; i++) { this.a[i * 6 + 1] = -1; this.a[i * 6 + 4] = 1; this.a[i * 6 + 2] = this.a[i * 6 + 5] = i && i < N - 1 ? 0 : 1; if (i < N - 1) I.push(2 * i, 2 * i + 1, 2 * i + 2, 2 * i + 1, 2 * i + 3, 2 * i + 2); }
      g.setAttribute('position', new THREE.BufferAttribute(this.p, 3)); g.setAttribute('a', new THREE.BufferAttribute(this.a, 3)); g.setIndex(I);
      this.m = new THREE.Mesh(g, new THREE.ShaderMaterial({ transparent: true, depthWrite: false, side: THREE.DoubleSide, blending: THREE.AdditiveBlending, uniforms: { c: { value: new THREE.Color(col) }, o: { value: 1 } }, vertexShader: 'attribute vec3 a;varying vec3 v;void main(){v=a;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}', fragmentShader: `uniform vec3 c;uniform float o;varying vec3 v;void main(){float d=length(v.yz);float k=${glow ? 'exp(-d*d*4.5)*.42+exp(-d*d*90.)' : '1.-smoothstep(.35,1.,d)'};gl_FragColor=vec4(c*k*v.x*o,1.);}` })); this.m.frustumCulled = false; this.m.renderOrder = 4; scene.add(this.m); }
    /* px = width on the screen, or a function: width in the world */ set(f, al, px, o = 1) { this.m.visible = o > .01; if (!this.m.visible) return; this.m.material.uniforms.o.value = o; const N = this.n, P = []; for (let i = 0; i <= N; i++) P.push(f(i / N));
      const put = (k, c, s, x) => { c.clone().sub(s).toArray(this.p, k * 6); c.clone().add(s).toArray(this.p, k * 6 + 3); this.a[k * 6] = this.a[k * 6 + 3] = al(x); };
      for (let i = 0; i <= N; i++) { const t = P[Math.min(N, i + 1)].clone().sub(P[Math.max(0, i - 1)]), v = cam.position.clone().sub(P[i]), s = t.cross(v).normalize().multiplyScalar(px.call ? px(i / N) : px * v.length() / 2059); put(i + 1, P[i], s, i / N);
        if (i === 0 || i === N) put(i ? N + 2 : 0, this.glow ? P[i].clone().addScaledVector(v.normalize().cross(s), i ? 1 : -1) : P[i], s, i / N); }
      this.g.attributes.position.needsUpdate = this.g.attributes.a.needsUpdate = true; } }
  const trail = new Rib(90, 0xd8f2ff, 1), arc = new Rib(140, 0x55d8ff, 1, true);
  const A = ll(...from), B = ll(...to), ANG = A.angleTo(B), AX = A.clone().cross(B).normalize();
  const at = s => A.clone().applyAxisAngle(AX, s), H = s => .034 * sm(s / .10) * sm((ANG - s) / .22) + .0022, pt = s => at(s).multiplyScalar(1 + H(s));
  const CT = [[40.71,-74],[51.5,-.13],[-23.55,-46.6],[35.68,139.7],[6.5,3.4],[28.6,77.2],[-33.9,151.2],[34,-118.2],[42.66,21.16],[30,31.2],[1.35,103.8],[19.4,-99.1],[59.3,18],[-1.3,36.8],[41,29],[-34.6,-58.4],[37.5,127],[48.86,2.35]];
  const PAIR = [[0,1],[0,2],[1,5],[8,3],[4,17],[12,9],[14,10],[7,0],[11,17],[13,5],[2,4],[16,10],[8,0],[9,13],[17,16],[15,2],[14,12],[6,10]].map(([a, b], i) => { const p = ll(...CT[a]), q = ll(...CT[b]), an = p.angleTo(q), ax = p.clone().cross(q).normalize(); return { f: k => p.clone().applyAxisAngle(ax, an * k).multiplyScalar(1.002 + an * .17 * Math.sin(Math.PI * k)), r: new Rib(48, [0x55d8ff, 0x7a8bff, 0xffc46b][i % 3], 1, true), o: (i * .37) % 1 }; });

  function jetAt(s, L, bank = 0, pitch = 0) { const u = at(s), f = AX.clone().cross(u).normalize(), l = u.clone().cross(f), p = pt(s); jet.visible = true;
    jet.matrixAutoUpdate = true; jet.position.copy(p); jet.quaternion.setFromRotationMatrix(new THREE.Matrix4().makeBasis(l, u, f)); jet.rotateX(-pitch); jet.rotateZ(bank); jet.scale.setScalar(L / JL); return { p, u, f, r: l.clone().negate() }; }
  const rel = (j, L, f, r, u) => add(j.p, j.f, L * f, j.r, L * r, j.u, L * u);
  const view = (pos, look, up, fov, near = .004) => { cam.position.copy(pos); cam.up.copy(up); cam.fov = fov; cam.near = near; cam.lookAt(look); cam.updateProjectionMatrix(); cam.updateMatrixWorld(); };
  const moon = (j, f, r, u) => jl.value.copy(j.f).multiplyScalar(f).addScaledVector(j.r, r).addScaledVector(j.u, u).normalize();
  const add = (p, ...a) => { const q = p.clone(); for (let i = 0; i < a.length; i += 2) q.addScaledVector(a[i], a[i + 1]); return q; };
  /* the globe from above (la, lo), dy = how far it sinks on the screen, roll = degrees: a way that goes north lies down to the right */
  const wide = (la, lo, d, fov, dy = 0, roll = 0) => { const n = ll(la, lo), up = V(0, 1, 0).addScaledVector(n, -n.y).normalize().applyAxisAngle(n, roll * R); view(n.clone().multiplyScalar(d), up.clone().multiplyScalar(dy), up, fov, .1); return { n, up, r: up.clone().cross(n) }; };
  const trailTo = (s, L, len, o) => trail.set(k => { const d = len * (1 - k), q = Math.max(.002, s - L * .37 - d); return pt(q).addScaledVector(at(q), L * 0.009 * Math.exp(-d / (L * .6))); }, k => Math.pow(k, 1.6) * .85 * sm((1 - k) * len / (L * .22)), k => L * mix(.034, .009, k), o);
  return { html, ren, PR, scene, cam, U, sun, earth, cloudM, jet, jl, jlc, jla, JL, Rib, trail, arc, A, B, ANG, AX, at, H, pt, PAIR, jetAt, rel, view, moon, add, wide, trailTo, rnd, gs };
}
