/* the Earth and the jet of the pages made by landing/build.mjs (it copies this file to lib/landing-<hash>.js, kept by browsers for a year) */
/* a real 3D Earth (same look as the login screen: dark ocean, country lines, gold city lights) lit by the sun from the upper left,
   so the left side is in daylight and the back is in the night; it turns slowly and starts over the visitor's country
   (Cloudflare trace, Europe without it). A small flat jet circles the Earth very slowly. */
const GEO_CENTERS = 'AF33.8,66;AL41.1,20.1;DZ28.2,2.6;AS-14.3,-170.7;AD42.5,1.6;AO-12.3,17.6;AI18.2,-63.1;AR-35.2,-65.2;AM40.3,44.9;AW12.5,-70;AU-25.6,134.4;AT47.6,14.1;AZ40.3,47.7;BS26.4,-77.3;BH26,50.5;BD23.9,90.2;BB13.2,-59.6;BY53.5,28;BE50.6,4.6;BZ17.2,-88.7;BJ9.6,2.3;BM32.3,-64.8;BT27.4,90.4;BO-16.7,-64.7;BA44.2,17.8;BW-22.2,23.8;BR-10.8,-53.1;BN4.5,114.6;BG42.8,25.2;BF12.3,-1.8;BI-3.4,29.9;KH12.7,104.9;CM5.7,12.7;CA57.9,-102.4;CF6.6,20.5;TD15.3,18.6;CL-35.7,-71.3;CN36.6,103.8;CO3.9,-73.1;KM-12.2,44.4;CG-0.8,15.2;CD-2.9,23.6;CR10,-84.2;CI7.6,-5.6;HR45.2,16.4;CU21.6,-78.9;CW12.2,-69;CY34.9,33;CZ49.7,15.3;DK56.2,9.4;DJ11.7,42.6;DM15.4,-61.4;DO18.9,-70.5;EC-1.4,-78.4;EG26.5,29.9;SV13.7,-88.9;GQ1.6,10.5;ER15.4,38.8;EE58.7,25.8;SZ-26.6,31.5;ET8.6,39.6;FK-51.7,-60.1;FJ-16.6,179.3;FI64.5,26.3;FR46.6,2.5;GA-0.6,11.8;GM13.5,-15.4;GE42.2,43.5;DE51.1,10.4;GH8,-1.2;GR39.5,22.6;GL74.7,-41.4;GD12.1,-61.7;GU13.4,144.8;GT15.7,-90.4;GG49.5,-2.6;GN10.4,-10.9;GW12.1,-14.9;GY4.8,-59;HT18.9,-72.7;HN14.8,-86.6;HK22.4,114.1;HU47.2,19.4;IS65,-18.6;IN22.9,79.6;ID-0.2,114;IR32.6,54.3;IQ33,43.7;IE53.2,-8.1;IM54.2,-4.5;IL31.5,35;IT43.5,12.1;JM18.2,-77.3;JP36.7,138;JE49.2,-2.1;JO31.2,36.8;KZ48.2,67.3;KE0.6,37.8;KI-2.8,-171.7;XK42.6,20.9;KW29.3,47.6;KG41.5,74.5;LA18.5,103.7;LV56.9,24.9;LB33.9,35.9;LS-29.6,28.2;LR6.5,-9.3;LY27,18;LI47.1,9.5;LT55.3,23.9;LU49.8,6.1;MG-19.4,46.7;MW-13.2,34.3;MY3.6,114.7;MV4.2,73.5;ML17.3,-3.5;MT35.9,14.4;MR20.3,-10.3;MU-20.3,57.6;MX23.9,-102.5;FM7.4,151.6;MD47.2,28.5;MC43.8,7.4;MN46.8,103.1;ME42.8,19.2;MS16.7,-62.2;MA29.8,-8.5;MZ-17.3,35.5;MM21.2,96.5;NA-22.1,17.2;NR-0.5,166.9;NP28.2,83.9;NL52.3,5.6;NC-21.3,165.5;NZ-44,170.5;NI12.8,-85;NE17.4,9.4;NG9.6,8.1;NU-19,-169.9;KP40.2,127.2;MK41.6,21.7;NO64.2,13.9;OM20.6,56.1;PK30,69.3;PW7.5,134.6;PS31.9,35.2;PA8.5,-80.1;PG-6.6,144.2;PY-23.2,-58.4;PE-9.2,-74.4;PH16,121.4;PL52.1,19.4;PT39.7,-8;PR18.2,-66.5;QA25.3,51.2;RO45.9,25;RU61,77.7;RW-2,29.9;SH-7.9,-14.4;LC13.9,-61;WS-13.9,-171.8;SM43.9,12.5;SA24.1,44.5;SN14.4,-14.5;RS44.2,20.8;SC-4.7,55.5;SL8.6,-11.8;SG1.4,103.8;SX18.1,-63.1;SK48.7,19.5;SI46.1,14.8;SB-8,159.2;SO4.8,45.7;ZA-29,25.2;KR36.5,127.9;SS7.3,30.2;ES40.4,-3.6;LK7.6,80.7;SD16,29.9;SR4.1,-55.9;SE62.8,16.7;CH46.8,8.2;SY35,38.5;TW23.8,121;TJ38.5,71;TZ-6.3,34.8;TH15.1,101;TL-8.8,125.9;TG8.5,1;TO-21.2,-175.2;TT10.4,-61.3;TN34.1,9.5;TR39,35.4;TM39.1,59.4;UG1.3,32.4;UA49.2,31.3;AE23.9,54.3;GB53.9,-2.5;US39.5,-99.1;UY-32.8,-56;UZ41.8,63.1;VU-15.2,166.8;VE7.1,-66.2;VN16.7,106.3;EH24.2,-12.2;YE15.9,47.5;ZM-13.5,27.8;ZW-19,29.9;AX60.2,20;AG17.1,-61.8;VG18.4,-64.6;CV16,-24;KY19.3,-81.3;CK-21.2,-159.8;FO62,-6.9;GF4,-53;PF-17.6,-149.4;GI36.1,-5.4;GP16.2,-61.6;MO22.2,113.5;MH7.1,171.2;MQ14.6,-61;YT-12.8,45.2;MP15.2,145.7;RE-21.1,55.5;BL17.9,-62.8;KN17.3,-62.7;MF18.1,-63.1;PM46.9,-56.3;VC13.2,-61.2;ST0.3,6.7;TK-9.2,-171.8;TC21.7,-71.8;TV-8.5,179.2;VA41.9,12.5;VI18.3,-64.9;WF-13.3,-176.2';
if (document.documentElement.className === 'droid') document.querySelectorAll('.badge').forEach(b => b.removeAttribute('target'));   // same window: Android opens the Play app, also from the browsers inside other apps
const cv = document.getElementById('earth'), D = Math.PI / 180;
const at = cc => { const m = GEO_CENTERS.match(new RegExp('(?:^|;)' + cc + '(-?[\\d.]+),(-?[\\d.]+)')); return m ? [+m[1], +m[2]] : null; };
let lon0 = 15, lat0 = 45, cc = ''; try { cc = localStorage.getItem('flyntro_cc') || ''; } catch (e) {}
const set = c => { const p = at(c); if (p) { lat0 = p[0]; lon0 = p[1]; } }; set(cc);
const trace = Promise.race([fetch('https://cloudflare.com/cdn-cgi/trace', { cache: 'no-store' }).then(r => r.text()).then(t => { const m = t.match(/loc=([A-Z]{2})/); if (m && at(m[1])) { if (!cc) set(m[1]); try { localStorage.setItem('flyntro_cc', m[1]); } catch (e) {} } }).catch(() => {}), new Promise(r => setTimeout(r, 2500))]);
const THREE = await import('./three-0.160.0.min.js');   // (our own copy, see lib/LICENSES.txt)

// the Earth's picture (equirectangular): R = land, G = country lines, B = city lights
const TW = 4096, TH = 2048, tc = document.createElement('canvas'); tc.width = TW; tc.height = TH;
const g = tc.getContext('2d'); g.fillStyle = '#000'; g.fillRect(0, 0, TW, TH);
const X = lo => (lo + 180) / 360 * TW, Y = la => (90 - la) / 180 * TH;
const [land, lines] = await Promise.all([
  fetch('lib/land-110m-2.0.2.json').then(r => r.json()).catch(() => null),
  fetch('icons/earth-lines.bin').then(r => r.arrayBuffer()).catch(() => null), trace]);
if (land && window.topojson) {
  // rings that cross the 180° line are unwrapped (and closed over the pole when they go all the way round, Antarctica),
  // then drawn three times, shifted by a full turn, so nothing smears across the map
  g.fillStyle = '#ff0000';
  for (const f of topojson.feature(land, land.objects.land).features) {
    const polys = f.geometry.type === 'Polygon' ? [f.geometry.coordinates] : f.geometry.coordinates;
    for (const poly of polys) for (const sh of [-360, 0, 360]) {
      g.beginPath();
      for (const ring of poly) {
        let prev = null; const pts = [];
        for (let [lo, la] of ring) { if (prev !== null) { while (lo - prev > 180) lo -= 360; while (lo - prev < -180) lo += 360; } pts.push([lo, la]); prev = lo; }
        const wrap = pts[pts.length - 1][0] - pts[0][0];
        if (Math.abs(wrap) > 180) { const pole = pts[0][1] < 0 ? -90 : 90; pts.push([pts[pts.length - 1][0], pole], [pts[0][0], pole]); }
        pts.forEach(([lo, la], k) => k ? g.lineTo(X(lo + sh), Y(la)) : g.moveTo(X(lo + sh), Y(la)));
        g.closePath();
      }
      g.fill('evenodd');
    }
  }
}
if (lines) {
  const a = new Int16Array(lines), ns = a[0], nl = a[1];
  g.globalCompositeOperation = 'lighter'; g.strokeStyle = '#00ff00'; g.lineWidth = 2.2; g.beginPath();
  for (let i = 0; i < ns; i++) { const k = 2 + i * 4, l1 = a[k] / 100, l2 = a[k + 2] / 100; if (Math.abs(l1 - l2) > 180) continue; g.moveTo(X(l1), Y(a[k + 1] / 100)); g.lineTo(X(l2), Y(a[k + 3] / 100)); }
  g.stroke();
}
const tex = new THREE.CanvasTexture(tc); tex.minFilter = THREE.LinearFilter; tex.generateMipmaps = false; tex.anisotropy = 4;

const renderer = new THREE.WebGLRenderer({ canvas: cv, alpha: true, antialias: true });
const scene = new THREE.Scene(), camera = new THREE.PerspectiveCamera(28, 1, 0.1, 100); camera.position.set(0, 0, 9);
const SUN = new THREE.Vector3(-1, 0.32, 0.12).normalize();   // from the left and a little above: daylight on the left, night on the right and at the back
const earthGrp = new THREE.Group(), tilt = new THREE.Group(), spin = new THREE.Group(); scene.add(earthGrp); earthGrp.add(tilt); tilt.add(spin);
tilt.rotation.x = Math.max(-50, Math.min(50, lat0 * .7)) * D;
const earthMat = new THREE.ShaderMaterial({
  uniforms: { map: { value: tex }, sun: { value: SUN } },
  vertexShader: `varying vec3 vO; varying vec3 vN; varying vec3 vW;
    void main() { vO = position; vN = normalize(mat3(modelMatrix) * normal); vec4 w = modelMatrix * vec4(position, 1.0); vW = w.xyz; gl_Position = projectionMatrix * viewMatrix * w; }`,
  fragmentShader: `uniform sampler2D map; uniform vec3 sun; varying vec3 vO; varying vec3 vN; varying vec3 vW;
    void main() {
      vec3 o = normalize(vO); float lon = atan(o.x, o.z), lat = asin(clamp(o.y, -1.0, 1.0));
      vec4 t = texture2D(map, vec2(lon / 6.2831853 + 0.5, lat / 3.1415927 + 0.5));
      vec3 N = normalize(vN), V = normalize(cameraPosition - vW); float d = dot(N, sun);
      float day = smoothstep(-0.12, 0.22, d);
      vec3 ocD = vec3(0.07, 0.25, 0.50), ldD = vec3(0.025, 0.05, 0.09);
      vec3 ocN = vec3(0.012, 0.03, 0.065), ldN = vec3(0.006, 0.012, 0.022);
      vec3 cD = mix(ocD, ldD, t.r) * (0.35 + 0.75 * max(d, 0.0)), cN = mix(ocN, ldN, t.r);
      vec3 c = mix(cN, cD, day);
      c += vec3(0.50, 0.85, 1.0) * t.g * mix(0.30, 0.55, day);                       // country lines
      float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0); c += vec3(0.16, 0.6, 1.0) * rim * (0.08 + 0.92 * day);
      gl_FragColor = vec4(pow(c, vec3(0.85)), 1.0);
    }` });
spin.add(new THREE.Mesh(new THREE.SphereGeometry(1, 128, 96), earthMat));
// city lights: gold dots on real cities (lat, lng), only on the night side; about every 10 s two or three go out and a few others come on, at random
const CITY = [35.68,139.69,28.61,77.21,31.23,121.47,-23.55,-46.63,19.43,-99.13,30.04,31.24,19.08,72.88,39.90,116.40,23.81,90.41,34.69,135.50,40.71,-74.01,24.86,67.01,-34.60,-58.38,41.01,28.98,22.57,88.36,6.52,3.38,14.60,120.98,-22.91,-43.17,55.76,37.62,34.05,-118.24,48.86,2.35,51.51,-0.13,-6.21,106.85,37.57,126.98,13.76,100.50,-12.05,-77.04,35.69,51.39,4.71,-74.07,-33.87,151.21,52.52,13.40,40.42,-3.70,41.90,12.50,43.65,-79.38,41.88,-87.63,-26.20,28.05,-1.29,36.82,-4.44,15.27,24.71,46.68,25.20,55.27,1.35,103.82,22.32,114.17,42.66,21.17,41.33,19.82,38.91,-77.04,45.42,-75.70,-35.28,149.13,39.93,32.86,37.98,23.73,48.21,16.37,52.23,21.01,50.45,30.52,59.33,18.07,59.91,10.75,38.72,-9.14,52.37,4.90,50.85,4.35,46.95,7.45,44.79,20.45,41.99,21.43,42.43,19.26,43.86,18.41,45.81,15.98,47.50,19.04,44.43,26.10,42.70,23.32,50.08,14.44,55.68,12.57,60.17,24.94,53.35,-6.26,-15.79,-47.88,-33.45,-70.67,10.48,-66.90,23.11,-82.37,64.15,-21.94,-41.29,174.78,9.03,38.74,36.75,3.06,33.31,44.36,34.56,69.21,33.68,73.05,21.03,105.85,3.14,101.69,25.03,121.57,51.17,71.45,47.89,106.91,46.06,14.51,47.38,8.54,48.14,11.58,53.55,9.99,50.11,8.68,45.46,9.19,41.39,2.17,43.30,5.37,53.48,-2.24,55.95,-3.19,53.90,27.56,56.95,24.11,54.69,25.28,59.44,24.75,59.93,30.34,40.41,49.87,41.72,44.79,40.18,44.51,33.51,36.28,33.89,35.50,31.77,35.21,31.95,35.93,25.29,51.53,29.38,47.98,24.45,54.38,23.59,58.41,31.55,74.34,27.72,85.32,13.08,80.27,17.39,78.49,6.93,79.86,16.84,96.17,10.82,106.63,23.13,113.26,22.54,114.06,30.57,104.07,30.59,114.31,34.34,108.94,43.24,76.89,41.30,69.24,55.01,82.93,43.12,131.89,35.18,129.08,39.04,125.76,-37.81,144.96,-27.47,153.03,-31.95,115.86,-36.85,174.76,33.57,-7.59,31.63,-7.98,36.81,10.18,32.89,13.19,15.50,32.56,14.72,-17.47,5.60,-0.19,5.36,-4.01,-8.84,13.23,-6.79,39.21,0.35,32.58,-33.92,18.42,-18.88,47.51,37.77,-122.42,47.61,-122.33,36.17,-115.14,39.74,-104.99,32.78,-96.80,29.76,-95.37,25.76,-80.19,33.75,-84.39,42.36,-71.06,39.95,-75.17,42.33,-83.05,33.45,-112.07,45.50,-73.57,49.28,-123.12,51.05,-114.07,14.63,-90.51,8.98,-79.52,-0.18,-78.47,-16.50,-68.15,-25.26,-57.58,-34.90,-56.16,-12.97,-38.50,-3.12,-60.02,61.22,-149.90,21.31,-157.86,64.18,-51.72,42.21,20.74,42.66,20.29,42.38,20.43,42.89,20.87,42.37,21.16,42.46,21.47,41.32,19.45,40.47,19.49,42.07,19.51,41.11,20.08,40.62,20.78,42.01,20.97,40.64,22.94,43.32,21.90,43.51,16.44,42.65,18.09,40.85,14.27,41.12,16.87,45.44,12.33,43.77,11.26,45.76,4.84,43.70,7.27,37.39,-5.98,39.47,-0.38,41.15,-8.61,50.94,6.96,48.78,9.18,46.20,6.14,50.06,19.94,38.42,27.14,36.90,30.71,46.48,30.72,55.86,-4.25,52.49,-1.90,57.71,11.97,60.39,5.32,6.45,3.4,9.06,7.49,12.0,8.52,7.38,3.93,11.85,13.16,5.55,-0.2,6.69,-1.62,12.37,-1.52,12.64,-8.0,13.51,2.11,9.54,-13.68,8.48,-13.23,6.31,-10.8,14.69,-17.44,18.09,-15.98,3.85,11.5,4.05,9.7,4.36,18.56,0.39,9.45,-4.26,15.24,-11.66,27.48,-15.42,28.28,-17.83,31.05,-20.15,28.58,-24.65,25.91,-22.56,17.08,-25.97,32.58,-29.86,31.02,-33.96,25.6,-29.12,26.21,-25.75,28.19,-19.84,34.84,-13.96,33.79,-6.17,35.74,-3.37,36.68,-4.04,39.67,0.52,35.27,-0.09,34.77,2.05,45.32,9.56,44.06,11.59,43.15,15.33,38.93,13.63,25.35,12.1,15.04,8.96,38.76,-1.95,30.06,-3.38,29.36,0.31,32.58,31.2,29.92,30.05,31.25,25.69,32.64,32.89,13.18,36.8,10.18,33.59,-7.62,34.03,-6.84,35.76,-5.83,35.7,-0.63,36.37,6.61,24.47,39.6,21.49,39.19,26.42,50.09,15.37,44.19,12.79,45.04,32.08,34.78,33.31,44.37,36.19,44.01,30.51,47.81,29.61,52.53,32.65,51.67,36.3,59.6,38.08,46.29,37.07,37.38,39.77,30.52,40.18,29.06,41.29,36.33,31.52,74.36,24.86,67.0,34.01,71.58,27.17,78.01,26.85,80.95,22.72,75.86,23.02,72.57,18.52,73.86,12.97,77.59,21.15,79.09,25.59,85.14,26.14,91.74,22.32,91.81,27.7,85.32,7.29,80.63,16.87,96.2,21.97,96.08,13.75,100.5,18.79,98.98,11.56,104.92,17.97,102.6,16.05,108.2,3.14,101.69,5.41,100.33,1.35,103.82,-6.2,106.85,-7.25,112.75,-6.91,107.61,3.6,98.67,-5.15,119.43,-8.65,115.22,10.31,123.89,7.07,125.61,14.6,120.98,22.54,114.06,30.27,120.15,32.06,118.8,29.56,106.55,31.23,121.47,36.07,120.38,38.04,114.51,41.8,123.43,45.75,126.65,43.82,125.32,34.75,113.65,25.04,102.72,26.65,106.63,36.06,103.83,43.83,87.62,47.92,106.92,35.18,136.91,34.39,132.45,33.59,130.4,43.06,141.35,38.27,140.87,35.87,128.6,37.45,126.7,-33.87,151.21,-34.93,138.6,-12.46,130.84,-19.26,146.82,-43.53,172.64,-17.75,177.45,-9.48,147.15,21.31,-157.86,19.43,-99.13,20.67,-103.35,25.67,-100.31,32.53,-117.04,29.1,-110.95,21.16,-86.85,14.08,-87.21,13.69,-89.19,12.11,-86.24,9.93,-84.08,18.47,-69.9,18.54,-72.34,18.0,-76.79,10.39,-75.51,6.24,-75.58,3.45,-76.53,-2.19,-79.89,-8.11,-79.03,-16.4,-71.54,-17.78,-63.18,-19.92,-43.94,-25.43,-49.27,-30.03,-51.23,-3.73,-38.53,-8.05,-34.9,-1.46,-48.5,-15.6,-56.1,-31.42,-64.18,-32.95,-60.65,-38.0,-57.56,-24.78,-65.41,-41.47,-72.94,-36.83,-73.05,10.49,-66.88,10.66,-71.61,4.6,-74.08,30.27,-97.74,29.42,-98.49,35.47,-97.52,39.1,-94.58,44.98,-93.27,41.26,-95.94,38.63,-90.2,36.16,-86.78,35.15,-90.05,32.3,-90.18,29.95,-90.07,30.33,-81.66,28.54,-81.38,27.95,-82.46,35.23,-80.84,35.78,-78.64,37.54,-77.44,39.29,-76.61,40.44,-79.99,41.5,-81.69,39.96,-83.0,39.77,-86.16,43.04,-87.91,42.89,-78.88,45.42,-75.7,46.81,-71.21,43.65,-79.38,49.9,-97.14,53.55,-113.49,45.52,-122.68,37.34,-121.89,38.58,-121.49,32.72,-117.16,35.08,-106.65,40.76,-111.89,61.22,-149.9,64.84,-147.72,55.03,82.92,56.84,60.6,54.99,73.37,52.29,104.28,48.48,135.07,62.03,129.73,43.24,76.95,38.56,68.77,37.95,58.38,39.65,66.96,42.87,74.59,55.8,49.1,53.2,50.15,47.22,39.72,48.71,44.5,51.67,39.18,56.33,44.0,58.0,56.25,68.97,33.07,64.54,40.54,59.94,30.31,46.97,31.99,49.84,24.03,50.0,36.23,48.46,35.05,53.9,27.57,54.69,25.28,45.04,38.98,41.69,44.8,40.37,49.84];
const NC = CITY.length / 2, cPos = new Float32Array(NC * 3), cA = new Float32Array(NC), cOn = new Uint8Array(NC), cSz = new Float32Array(NC);
for (let i = 0; i < NC; i++) {
  const la = CITY[i * 2] * D, lo = CITY[i * 2 + 1] * D;
  cPos.set([Math.cos(la) * Math.sin(lo) * 1.003, Math.sin(la) * 1.003, Math.cos(la) * Math.cos(lo) * 1.003], i * 3);
  cOn[i] = Math.random() < 0.5 ? 1 : 0; cA[i] = cOn[i]; cSz[i] = 3.4 + Math.random() * 2.4;
}
const cGeo = new THREE.BufferGeometry(); cGeo.setAttribute('position', new THREE.BufferAttribute(cPos, 3)); cGeo.setAttribute('a', new THREE.BufferAttribute(cA, 1)); cGeo.setAttribute('sz', new THREE.BufferAttribute(cSz, 1));
const cityMat = new THREE.ShaderMaterial({ uniforms: { sun: { value: SUN }, px: { value: Math.min(2, devicePixelRatio || 1) } }, transparent: true, depthWrite: false,
  blending: THREE.CustomBlending, blendSrc: THREE.OneFactor, blendDst: THREE.OneFactor, blendSrcAlpha: THREE.OneFactor, blendDstAlpha: THREE.OneFactor,
  vertexShader: `attribute float a; attribute float sz; uniform vec3 sun; uniform float px; varying float vA;
    void main() { vec3 n = normalize(mat3(modelMatrix) * position); vA = a * (1.0 - smoothstep(-0.15, 0.12, dot(n, sun)));
      gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0); gl_PointSize = sz * px; }`,
  fragmentShader: `varying float vA; void main() { float r = length(gl_PointCoord - 0.5) * 2.0; float k = smoothstep(1.0, 0.0, r); if (vA * k < 0.01) discard;
    vec3 c = vec3(1.0, 0.8, 0.42) * k * k * vA * 1.4; gl_FragColor = vec4(c, max(c.r, max(c.g, c.b))); }` });
spin.add(new THREE.Points(cGeo, cityMat));
const pick = want => { const ids = []; for (let i = 0; i < NC; i++) if (cOn[i] === want) ids.push(i); return ids.length ? ids[Math.floor(Math.random() * ids.length)] : -1; };
let cNext = 8;
const cityTick = (s, dt) => {
  if (s > cNext) {
    cNext = s + 8 + Math.random() * 4;   // about every 10 seconds
    const on = cOn.reduce((x, y) => x + y, 0), out = 2 + Math.floor(Math.random() * 2), add = on > NC * 0.7 ? out : 4 + Math.floor(Math.random() * 3);
    for (let k = 0; k < out; k++) { const i = pick(1); if (i >= 0) cOn[i] = 0; }
    for (let k = 0; k < add; k++) { const i = pick(0); if (i >= 0) cOn[i] = 1; }
  }
  let ch = false; for (let i = 0; i < NC; i++) { const v = cA[i], tg = cOn[i]; if (v !== tg) { cA[i] = tg ? Math.min(1, v + dt / 1.5) : Math.max(0, v - dt / 1.5); ch = true; } }
  if (ch) cGeo.attributes.a.needsUpdate = true;
};
spin.rotation.y = -lon0 * D;
// atmosphere: a soft blue glow around the edge, bright on the day side, faint on the night side
earthGrp.add(new THREE.Mesh(new THREE.SphereGeometry(1.1, 96, 64), new THREE.ShaderMaterial({
  uniforms: { sun: { value: SUN } }, side: THREE.BackSide, transparent: true, depthWrite: false,
  blending: THREE.CustomBlending, blendSrc: THREE.OneFactor, blendDst: THREE.OneFactor, blendSrcAlpha: THREE.OneFactor, blendDstAlpha: THREE.OneFactor,
  vertexShader: `varying vec3 vN; varying vec3 vW; void main() { vN = normalize(mat3(modelMatrix) * normal); vec4 w = modelMatrix * vec4(position, 1.0); vW = w.xyz; gl_Position = projectionMatrix * viewMatrix * w; }`,
  fragmentShader: `uniform vec3 sun; varying vec3 vN; varying vec3 vW;
    void main() { vec3 N = normalize(vN), V = normalize(cameraPosition - vW);
      float g = pow(smoothstep(0.0, 0.42, -dot(N, V)), 2.2);
      float day = 0.12 + 0.88 * smoothstep(-0.35, 0.55, dot(N, sun));
      vec3 c = vec3(0.16, 0.6, 1.0) * g * day * 0.85;
      gl_FragColor = vec4(c, max(c.b, max(c.g, c.r))); }` })));

// stars far away
{ const n = 900, p = new Float32Array(n * 3); let s = 11; const r = () => (s = (s * 16807) % 2147483647) / 2147483647;
  for (let i = 0; i < n; i++) { const u = r() * 2 - 1, a = r() * 6.2832, k = Math.sqrt(1 - u * u); p.set([k * Math.cos(a) * 40, u * 40, k * Math.sin(a) * 40 - 20], i * 3); }
  const sg = new THREE.BufferGeometry(); sg.setAttribute('position', new THREE.BufferAttribute(p, 3));
  scene.add(new THREE.Points(sg, new THREE.PointsMaterial({ color: 0xffffff, size: 1.3, sizeAttenuation: false, transparent: true, opacity: .55 }))); }

// a small flat (2D) jet on its own layer above the Earth, never more than ONE. Its route is fixed on screen: it comes up from behind the Earth's
// lower left edge, crosses it in a gentle arc (Europe at the start) and goes down behind the upper right edge (towards Russia). When it is
// completely gone its line goes after it, and then the next jet comes up on the left. The route is an arc on the Earth's disc as the camera sees it,
// lifted onto the ball: near the edge the jet looks flatter, like a real one that flies over the horizon, and it never turns round there.
const fly = document.getElementById('fly'), fg = fly.getContext('2d');
const ALT = .02, SPEED = .042, PAUSE = 2, FADE = 2.4, RN = 480;   // height over the ground (the Earth's radius = 1), radians a second in the middle (about 50 s from edge to edge), seconds between two jets, seconds until the line is gone, points of the route
// the jet from above (the flat shape), from the side and from behind: [right, forward, up]; the last two only show at the Earth's edge
const HALF = [[0, 12, 0], [.8, 11.65, 0], [1.34, 10.75, 0], [1.62, 9.45, 0], [1.7, 8, 0], [1.7, 2.6, 0], [11.5, -3.6, 1], [11.5, -5.6, 1], [1.7, -2.6, 0], [1.5, -8.4, 0], [4.6, -10.8, .5], [4.6, -12.2, .5], [0, -11.2, 0]];
const JET = [HALF.concat(HALF.slice(1, -1).reverse().map(([x, y, z]) => [-x, y, z])),
  [[0, 12, 0], [0, 8, 1.6], [0, -6.4, 1.7], [0, -10.4, 5.4], [0, -12.4, 5.4], [0, -11, .6], [0, -6, -1.3], [0, 8, -1.6]],
  Array.from({ length: 12 }, (_, i) => [1.7 * Math.cos(i * Math.PI / 6), 0, 1.7 * Math.sin(i * Math.PI / 6)])];
const wv = new THREE.Vector3(), P = new THREE.Vector3(), N = new THREE.Vector3(), F = new THREE.Vector3(), S = new THREE.Vector3();
let W = 0, H = 0, dprF = 1, U = 1;   // U: the page's size unit (rem / 16), so the jet, the line and the lights grow on big screens
let phone = false, unit = 1, outside = null;   // unit: the jet's size; outside: everything but the Earth
let way = [], at1 = {};   // way: the points of the route { n: direction from the Earth's centre, d: distance flown, t: second, x, y: on screen }; at1: the points where something happens, see makeRoute
const onScreen = v => { v.project(camera); return { x: (v.x + 1) / 2 * W, y: (1 - v.y) / 2 * H }; };
const above = (n, h, o) => o.copy(earthGrp.position).addScaledVector(n, earthGrp.scale.x * (1 + h));
const find = (key, v) => { let i = 0, j = RN; while (j - i > 1) { const m = (i + j) >> 1; way[m][key] > v ? j = m : i = m; } return i + (v - way[i][key]) / (way[j][key] - way[i][key]); };   // (a point between two points: 12.3)
const dir = (u, o) => { const i = Math.max(0, Math.min(RN - 1, Math.floor(u))); return o.copy(way[i].n).lerp(way[i + 1].n, u - i).normalize(); };
// from: the angle on the Earth's edge where it comes up; cx, pr: the Earth's middle and size on screen (it goes down at 30 degrees, or higher where the edge can be seen)
function makeRoute(from, cx, pr) {
  const C = earthGrp.position, R = earthGrp.scale.x, E = camera.position, V = E.clone().sub(C), far = V.length(); V.divideScalar(far);
  const up = new THREE.Vector3(0, 1, 0).addScaledVector(V, -V.y).normalize(), right = up.clone().cross(V);
  const K = C.clone().addScaledVector(V, R * R / far), kr = R * Math.sqrt(1 - R * R / far / far);   // the circle on the ball that the camera sees as the Earth's edge
  const disc = (x, y) => wv.copy(K).addScaledVector(right, x * kr).addScaledVector(up, y * kr);
  const to = Math.max(30, Math.acos(Math.min(1, (W - 24 * U - cx) / pr)) / D), bow = .2 - .7 * Math.cos((from - to) / 2 * D) ** 2;   // (the arc bends up a little; less when it does not cross the middle of the Earth)
  const x0 = Math.cos(from * D), y0 = Math.sin(from * D), x1 = Math.cos(to * D), y1 = Math.sin(to * D), hx = (x1 - x0) / 2, hy = (y1 - y0) / 2, h = Math.hypot(hx, hy);
  const q = Math.PI * .13, edge = RN * q / (Math.PI + 2 * q);   // the route goes on a little behind the Earth, back on the same line
  way = []; let d = 0, t = 0;
  for (let i = 0; i <= RN; i++) {
    const a = -q + (Math.PI + 2 * q) * i / RN, c = -Math.cos(a), k = Math.sin(a), b = bow * k * k / h;
    const ray = disc((x0 + x1) / 2 + hx * c - hy * b, (y0 + y1) / 2 + hy * c + hx * b).sub(E).normalize(), m = -far * ray.dot(V);
    const n = E.clone().addScaledVector(ray, m - Math.sign(k) * Math.sqrt(Math.max(0, R * R - far * far + m * m))).sub(C).normalize();   // where the line of sight meets the ball, in front or at the back
    // the same speed all the way over the ground would look like standing still at the edge: the jet flies up to 4 times as fast there
    if (i) { const e = n.distanceTo(way[i - 1].n); d += e; t += e / SPEED * Math.max(.25, Math.sqrt(Math.max(0, -ray.dot(n)))); }
    way.push({ n, d, t });
  }
  unit = 1.05 * U * 2 * Math.tan(camera.fov / 2 * D) * (E.z - above(way[RN / 2].n, ALT, P).z) / H;   // as big as it was in the middle of the Earth, smaller far away
  for (const w of way) Object.assign(w, onScreen(above(w.n, ALT, P)));
  const over = (i, high) => -above(way[i].n, high, P).sub(E).normalize().dot(V) > Math.sqrt(1 - R * R / far / far);   // is a point at this height in front of the Earth's disc (or hidden behind it)?
  const top = ALT + 8 * unit / R; let i0 = RN / 2, i1 = i0, start = 0, end = RN - 1;
  while (over(i0, ALT)) i0--; while (over(i1, ALT)) i1++; while (over(start, top)) start++; while (way[start].x < -20 * U) start++; while (over(end, top)) end--;
  at1 = { start, rise: edge, in: i0 + 1, out: i1 - 1, set: RN - edge, end };   // the jet begins to show (on phones: at the side of the screen), is highest over the edge, comes in over the Earth, leaves it, is highest again, has gone
  outside = new Path2D(); outside.rect(-9, -9, W + 18, H + 18);
  for (let i = 0; i < 240; i++) { const o = onScreen(disc(Math.cos(i * 1.5 * D), Math.sin(i * 1.5 * D))); i ? outside.lineTo(o.x, o.y) : outside.moveTo(o.x, o.y); } outside.closePath();
}
function drawLine(u, gone) {   // the line from the Earth's left edge to the point u; gone: from 0 to 1 it goes after its jet
  if (u <= at1.in) return;   // (the jet is not over the Earth yet)
  const i = Math.floor(u), A = way[at1.in], Z = way[i], Y = way[i + 1], x = Z.x + (Y.x - Z.x) * (u - i), y = Z.y + (Y.y - Z.y) * (u - i);
  const g = fg.createLinearGradient(A.x, A.y, x, y);
  for (let k = 0; k <= 1; k += .125) g.addColorStop(k, `rgba(225,242,255,${((.12 + .78 * k) * Math.min(1, Math.max(0, 1 + 2 * k - 3 * gone))).toFixed(3)})`);   // brighter near the jet
  fg.strokeStyle = g; fg.lineWidth = 2 * U; fg.lineCap = fg.lineJoin = 'round'; fg.beginPath(); fg.moveTo(A.x, A.y); for (let j = at1.in + 1; j <= i; j++) fg.lineTo(way[j].x, way[j].y); fg.lineTo(x, y); fg.stroke();
}
function drawJet(u) {
  dir(u, N); above(N, ALT, P); dir(u + .5, F).sub(dir(u - .5, S)).addScaledVector(N, -F.dot(N)).normalize(); S.crossVectors(F, N);
  const edge = u < at1.rise || u > at1.set, face = edge ? 0 : Math.min(1, 4 * wv.copy(camera.position).sub(P).normalize().dot(N));   // face: 1 = seen from above, 0 = at the edge, seen from behind
  fg.save(); if (edge) fg.clip(outside, 'evenodd');   // (the Earth hides it bit by bit)
  fg.beginPath();
  for (const shape of JET) {
    const o = shape.map(([x, y, z]) => onScreen(wv.copy(P).addScaledVector(S, x * unit).addScaledVector(F, y * unit).addScaledVector(N, z * unit)));
    if (o.reduce((a, c, i) => { const e = o[(i + 1) % o.length]; return a + c.x * e.y - e.x * c.y; }, 0) < 0) o.reverse();   // (all the same way round, so together they are one shape)
    o.forEach((c, i) => i ? fg.lineTo(c.x, c.y) : fg.moveTo(c.x, c.y)); fg.closePath();
  }
  fg.shadowColor = `rgba(95,227,255,${face})`; fg.shadowBlur = 10; fg.fillStyle = fg.strokeStyle = '#fff'; fg.fill();
  fg.shadowColor = 'transparent'; fg.lineWidth = (1.1 - .6 * face) * U; fg.lineJoin = 'round'; fg.stroke(); fg.restore();
}

const size = () => {
  const gl = document.getElementById('globe').getBoundingClientRect(); phone = gl.height > 0;
  W = cv.clientWidth || innerWidth; H = cv.clientHeight || innerHeight; U = (parseFloat(getComputedStyle(document.documentElement).fontSize) || 16) / 16; dprF = Math.min(phone ? 1.5 : 2, devicePixelRatio || 1); fly.width = W * dprF; fly.height = H * dprF; renderer.setPixelRatio(dprF); renderer.setSize(W, H, false); cityMat.uniforms.px.value = dprF * U;
  camera.aspect = W / H; camera.updateProjectionMatrix(); camera.updateMatrixWorld();
  const h = camera.position.z * Math.tan(camera.fov / 2 * D), ppu = H / 2 / h;   // pixels per world unit at the Earth's distance
  // the Earth fills the space right of the text: as big as the height allows; on narrow screens it may go past the right edge
  const mr = document.getElementById('main').getBoundingClientRect().right, gap = Math.max(30, W * .03);
  if (gl.height) {   // phones: the Earth's top edge is a little under the button, the rest fades out above the cards
    const R = Math.min(W * .62, H * .42), top = gl.top + scrollY + Math.max(18, gl.height * .08);
    earthGrp.scale.setScalar(R / ppu); earthGrp.position.set(0, (H / 2 - top - R) / ppu, 0); makeRoute(180 - Math.asin(Math.max(-.3, Math.min(.6, 1 - (H * .84 - top) / R))) / D, W / 2, R); return;   // (the route stays over the part that can be seen)
  }
  const R = Math.max(150, Math.min(H * .4, (W - mr) * .42 + H * .08)), room = W - mr - gap;
  const cx = Math.max(mr + gap + R * 1.15, mr + gap + room / 2);
  earthGrp.scale.setScalar(R / ppu); earthGrp.position.set((cx - W / 2) / ppu, 0, 0); makeRoute(208, cx, R);
};
size(); addEventListener('resize', () => { if (cv.clientWidth !== W || cv.clientHeight !== H) size(); });   // (not when only the address bar of the phone slides away)
document.fonts && document.fonts.ready.then(size);   // the text above the Earth may be higher or lower with the real letters
let scrolled = -1e9, s = 0; addEventListener('scroll', () => { scrolled = performance.now(); }, { passive: true });
let last = 0;
const frame = t => {
  requestAnimationFrame(frame);
  if (document.hidden || t - last < 30 || scrollY > H || (phone && performance.now() - scrolled < 120)) { if (t - last > 200) last = t - 33; return; }
  s += Math.min(200, t - last) / 1000; last = t;   // (the picture rests once the Earth is out of view, and on phones while the page is being scrolled, so the scrolling gets all the power)
  cityTick(s, Math.min(0.2, (t - (frame.lt || t)) / 1000)); frame.lt = t;
  spin.rotation.y = (-lon0 + s * 1.2) * D;            // the Earth: about 1.2 degrees a second
  renderer.render(scene, camera);
  fg.setTransform(dprF, 0, 0, dprF, 0, 0); fg.clearRect(0, 0, W, H);
  const t0 = way[at1.start].t, trip = way[at1.end].t - t0, r = s % (trip + PAUSE), since = r > trip ? r - trip : s > trip ? r + PAUSE : FADE;   // since: seconds since the last jet went down
  if (since < FADE) drawLine(at1.out, since / FADE);
  if (r < trip) {
    const u = find('t', t0 + r), i = Math.floor(u), tail = find('d', way[i].d + (way[i + 1].d - way[i].d) * (u - i) - 8 * unit / earthGrp.scale.x);   // (the line begins under the jet's tail)
    drawLine(tail < at1.out ? tail : Math.max(at1.out, Math.min(tail, 2 * at1.set - tail)), 0); drawJet(u);   // (the end of the line goes down with the jet)
  }
};
requestAnimationFrame(frame); requestAnimationFrame(() => cv.classList.add('on'));
