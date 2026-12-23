const CACHE_VERSION = "lendbook-static-v1";
const STATIC_ASSETS = [
  "./",
  "./index.html",
  "./styles.css",
  "./app.js",
  "./manifest.webmanifest",
  "./icons/icon-192.png",
  "./icons/icon-512.png",
  "./icons/icon-maskable-512.png",
  "./icons/apple-touch-icon.png",
  "./icons/favicon-32.png",
  "./icons/empty-ledger.jpg",
];

// Normalized pathname allowlist so only safe, non-sensitive static app assets are ever cached.
const STATIC_ALLOWLIST = new Set(
  STATIC_ASSETS.map((asset) => new URL(asset, self.location.href).pathname)
);

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches
      .open(CACHE_VERSION)
      .then((cache) => cache.addAll(STATIC_ASSETS))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) =>
        Promise.all(
          keys
            .filter((key) => key !== CACHE_VERSION)
            .map((key) => caches.delete(key))
        )
      )
      .then(() => self.clients.claim())
  );
});

self.addEventListener("fetch", (event) => {
  const { request } = event;

  // Never cache non-GET requests (mutations, payments, form submissions, auth calls).
  if (request.method !== "GET") {
    return;
  }

  const url = new URL(request.url);

  // Never cache cross-origin responses, Firebase/Firestore endpoints, or private APIs.
  if (url.origin !== self.location.origin) {
    return;
  }

  // Only handle explicitly allowlisted static shell assets.
  if (!STATIC_ALLOWLIST.has(url.pathname)) {
    return;
  }

  // For HTML navigation, prefer network first so app updates apply immediately.
  if (request.mode === "navigate" || url.pathname.endsWith("/index.html")) {
    event.respondWith(
      fetch(request)
        .then((response) => {
          if (response && response.ok && response.type === "basic") {
            const copy = response.clone();
            caches.open(CACHE_VERSION).then((cache) => cache.put(request, copy));
          }
          return response;
        })
        .catch(() => caches.match("./index.html"))
    );
    return;
  }

  // For static CSS/JS/manifest/icons: stale-while-revalidate so assets stay fast yet fresh.
  event.respondWith(
    caches.match(request).then((cached) => {
      const networkFetch = fetch(request)
        .then((response) => {
          if (response && response.ok && response.type === "basic") {
            const copy = response.clone();
            caches.open(CACHE_VERSION).then((cache) => cache.put(request, copy));
          }
          return response;
        })
        .catch(() => cached);

      return cached || networkFetch;
    })
  );
});
