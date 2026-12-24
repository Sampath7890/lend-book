const CACHE_VERSION = "lendbook-static-v3";
const ASSET_VERSION = "20261224-1";
const STATIC_ASSETS = [
  "./",
  "./index.html",
  `./styles.css?v=${ASSET_VERSION}`,
  `./app.js?v=${ASSET_VERSION}`,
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
const NETWORK_FIRST_ASSETS = new Set([
  new URL("./app.js", self.location.href).pathname,
  new URL("./styles.css", self.location.href).pathname,
]);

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

  // Only handle explicitly allowlisted static app shell assets.
  if (!STATIC_ALLOWLIST.has(url.pathname)) {
    return;
  }

  const isNavigation = request.mode === "navigate" || url.pathname.endsWith("/index.html");
  const mustFetchFresh = isNavigation || NETWORK_FIRST_ASSETS.has(url.pathname);

  if (mustFetchFresh) {
    // Always prefer the deployed HTML, JavaScript, and CSS.
    // Use the last cached copy only when the network is unavailable.
    event.respondWith(
      fetch(request)
        .then((response) => {
          if (response && response.ok && response.type === "basic") {
            const copy = response.clone();
            caches.open(CACHE_VERSION).then((cache) => cache.put(request, copy));
          }
          return response;
        })
        .catch(async () => {
          const cached = await caches.match(request);
          return cached || caches.match("./index.html");
        })
    );
    return;
  }

  // Static images and manifest: stale-while-revalidate.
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
