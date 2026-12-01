// Offline shell: network first so updates show at once, cache as fallback. GitHub API calls are never cached.
const CACHE = "checkin-v1";
const SHELL = ["./", "index.html", "logic.js", "manifest.webmanifest", "icon-192.png", "icon-512.png",
               "record.html", "rec.js", "commands.csv"];

self.addEventListener("install", (e) => e.waitUntil(caches.open(CACHE).then((c) => c.addAll(SHELL))));
self.addEventListener("fetch", (e) => {
  if (new URL(e.request.url).origin !== location.origin) return;
  e.respondWith(fetch(e.request)
    .then((r) => { const copy = r.clone(); caches.open(CACHE).then((c) => c.put(e.request, copy)); return r; })
    .catch(() => caches.match(e.request)));
});
