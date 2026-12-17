// Já Aí — guarda o site para abrir rápido; o catálogo e as encomendas vão sempre ao servidor.
const CACHE = 'jaai-v1';
const BASE = ['/', '/index.html', '/manifest.webmanifest', '/icone-192.png', '/apple-touch-icon.png'];
self.addEventListener('install', e => {
  e.waitUntil(caches.open(CACHE).then(c => c.addAll(BASE)).then(() => self.skipWaiting()));
});
self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== CACHE).map(k => caches.delete(k)))).then(() => self.clients.claim()));
});
self.addEventListener('fetch', e => {
  const r = e.request;
  if (r.method !== 'GET' || new URL(r.url).origin !== location.origin) return; // servidor e mapas: sempre pela rede
  e.respondWith(
    fetch(r).then(res => {
      const copia = res.clone();
      caches.open(CACHE).then(c => c.put(r, copia));
      return res;
    }).catch(() => caches.match(r).then(m => m || caches.match('/')))
  );
});
