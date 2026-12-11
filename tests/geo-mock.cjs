// The e2e tests never call BigDataCloud or Open-Meteo (geocoding + time zone) from a server: BigDataCloud bans an address that uses its free
// client-side API that way (it banned the test machine on 2026-12-11) and Open-Meteo answers 429 when one address asks too often.
// These fixed answers stand in for those services.
const CITIES = [['Pristina', 'XK', 42.6629, 21.1655, 'Europe/Belgrade'], ['Gjilan', 'XK', 42.4635, 21.4694, 'Europe/Belgrade'], ['London', 'GB', 51.5072, -0.1276, 'Europe/London'], ['Tirana', 'AL', 41.3275, 19.8187, 'Europe/Tirane']];
const near = (la, lo) => CITIES.reduce((b, c) => Math.hypot(c[2] - la, c[3] - lo) < Math.hypot(b[2] - la, b[3] - lo) ? c : b);
const json = body => ({ status: 200, contentType: 'application/json', headers: { 'access-control-allow-origin': '*' }, body: JSON.stringify(body) });
module.exports = async function geoMock(ctx) {
  await ctx.route('https://api.bigdatacloud.net/**', route => {
    const u = new URL(route.request().url()), la = +u.searchParams.get('latitude'), lo = +u.searchParams.get('longitude'), c = near(la, lo);
    return route.fulfill(json({ latitude: la, longitude: lo, lookupSource: 'coordinates', city: c[0], locality: c[0], countryCode: c[1] }));
  });
  await ctx.route('https://geocoding-api.open-meteo.com/**', route => {
    const q = (new URL(route.request().url()).searchParams.get('name') || '').toLowerCase();
    return route.fulfill(json({ results: CITIES.filter(c => c[0].toLowerCase().startsWith(q)).map(c => ({ name: c[0], country_code: c[1], latitude: c[2], longitude: c[3], feature_code: 'PPLA' })) }));
  });
  await ctx.route('https://api.open-meteo.com/**', route => {   // time zone of a city (zoneOf)
    const u = new URL(route.request().url()), la = +u.searchParams.get('latitude'), lo = +u.searchParams.get('longitude');
    return route.fulfill(json({ latitude: la, longitude: lo, timezone: near(la, lo)[4] }));
  });
};
