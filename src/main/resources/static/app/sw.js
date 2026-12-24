// Keeps a copy of the app's own files, so that it opens in a garage without signal.
// The parking data is kept by api.js, not here.

const CACHE = 'dodo-app';
const FILES = [
  './', 'app.css', 'map.css', 'app.js', 'api.js', 'booking.js', 'dom.js', 'format.js', 'map.js', 'rules.js', 'screens.js',
  'manifest.webmanifest', '../brand/brand.css', '../brand/logo.svg',
  '../brand/fonts/sofia-sans-cyrillic-wght-normal.woff2',
  '../brand/fonts/sofia-sans-latin-wght-normal.woff2',
  '../brand/fonts/sofia-sans-extra-condensed-cyrillic-wght-normal.woff2',
  '../brand/fonts/sofia-sans-extra-condensed-latin-wght-normal.woff2',
];

self.addEventListener('install', event => {
  event.waitUntil(caches.open(CACHE).then(cache => cache.addAll(FILES)));
  self.skipWaiting();
});

self.addEventListener('activate', event => event.waitUntil(self.clients.claim()));

// The network comes first, so a new version shows at once. The copy is only for when there is none.
self.addEventListener('fetch', event => {
  const { pathname, origin } = new URL(event.request.url);
  const isOwnFile = origin === location.origin && (pathname.startsWith('/app/') || pathname.startsWith('/brand/'));
  if (event.request.method !== 'GET' || !isOwnFile) return;
  event.respondWith(fetchAndKeep(event.request));
});

async function fetchAndKeep(request) {
  const cache = await caches.open(CACHE);
  try {
    const response = await fetch(request);
    if (response.ok) await cache.put(request, response.clone());
    return response;
  } catch (error) {
    const kept = await cache.match(request);
    if (kept) return kept;
    throw error;
  }
}
