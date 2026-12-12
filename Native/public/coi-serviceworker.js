/*
 * Web preview only (never part of the Android app).
 *
 * The browser version of SQLite needs SharedArrayBuffer, which browsers only
 * allow on "cross-origin isolated" pages: pages served with the two headers
 * below. Expo's dev server can't add headers to the page itself, so this
 * service worker adds them to every same-origin response instead.
 */
self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', (event) => event.waitUntil(self.clients.claim()));

self.addEventListener('fetch', (event) => {
  const request = event.request;
  if (new URL(request.url).origin !== self.location.origin) return;
  if (request.cache === 'only-if-cached' && request.mode !== 'same-origin') return;

  event.respondWith(
    fetch(request).then((response) => {
      if (response.status === 0) return response; // opaque, leave alone
      const headers = new Headers(response.headers);
      headers.set('Cross-Origin-Opener-Policy', 'same-origin');
      headers.set('Cross-Origin-Embedder-Policy', 'credentialless');
      return new Response(response.body, { status: response.status, statusText: response.statusText, headers });
    }),
  );
});
