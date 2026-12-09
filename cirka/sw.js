/* Cirday Cirka — service worker. Network first, saved copy when offline.
   Cirka oo dhan waxaa lagu xisaabiyaa telefoonka, sidaa darteed app-ku internet la'aan ayuu ku shaqeeyaa marka hal mar la furo.
   Marka app-ka la beddelo, kordhi VERSION. */
const VERSION = "cirday-cirka-v394";
const CORE = ["./", "./index.html", "./manifest.webmanifest", "./icons/icon-192.png", "./icons/icon-512.png", "./icons/icon-maskable-512.png", "./icons/apple-touch-icon.png", "./icons/favicon-32.png"];
self.addEventListener("install", e => { self.skipWaiting(); e.waitUntil(caches.open(VERSION).then(c => Promise.all(CORE.map(u => c.add(u).catch(() => {}))))); });
self.addEventListener("activate", e => { e.waitUntil((async () => {
  const keys = await caches.keys();
  await Promise.all(keys.filter(k => k.startsWith("cirday-cirka-") && k !== VERSION).map(k => caches.delete(k)));
  await self.clients.claim();
})()); });
self.addEventListener("fetch", e => {
  const req = e.request; if (req.method !== "GET") return;
  const url = new URL(req.url), mine = url.origin === self.location.origin;
  if (!(mine || url.hostname.endsWith("gstatic.com") || url.hostname === "fonts.googleapis.com")) return;
  e.respondWith((async () => {
    try { const fresh = await fetch(req, mine ? {cache: "no-cache"} : undefined); if (fresh.ok || fresh.type === "opaque") { const c = fresh.clone(); caches.open(VERSION).then(x => x.put(req, c)).catch(() => {}); } return fresh; }
    catch (err) { const hit = await caches.match(req, {ignoreSearch: mine}); if (hit) return hit;
      if (req.mode === "navigate") { const h = await caches.match("./index.html"); if (h) return h; } throw err; }
  })());
});
