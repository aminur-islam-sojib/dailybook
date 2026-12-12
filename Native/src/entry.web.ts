// Web preview entry (never part of the Android app).
//
// 1. The browser version of SQLite needs a "cross-origin isolated" page.
//    public/coi-serviceworker.js makes the page isolated; the first visit
//    installs it and reloads once.
// 2. SQLite runs in a background worker that must finish loading before the
//    app opens the database synchronously (src/db/client.ts). Opening any
//    database asynchronously once waits for it.
// 3. The browser lets only one tab open the database file at a time. A lock
//    makes a second tab wait with a clear message, then start by itself
//    when the first tab closes.
import { openDatabaseAsync } from 'expo-sqlite';

const RELOAD_FLAG = 'daybook-coi-reload';
const TAB_LOCK = 'daybook-database';

/** What the browser reports; printed to the console (and the Expo terminal). */
function diagnostics(): string {
  return [
    `crossOriginIsolated=${String(window.crossOriginIsolated)}`,
    `SharedArrayBuffer=${typeof SharedArrayBuffer}`,
    `secureContext=${String(window.isSecureContext)}`,
    `serviceWorkerActive=${String(!!navigator.serviceWorker?.controller)}`,
    `url=${window.location.origin}`,
    `browser=${navigator.userAgent}`,
  ].join(' | ');
}

/** SQLite's browser build needs SharedArrayBuffer; that's the real test. */
const hasSharedMemory = () => typeof SharedArrayBuffer !== 'undefined';

async function ensureCrossOriginIsolated(): Promise<boolean> {
  if (hasSharedMemory()) {
    sessionStorage.removeItem(RELOAD_FLAG);
    return true;
  }
  if (!window.isSecureContext || !('serviceWorker' in navigator)) return false;
  await navigator.serviceWorker.register('/coi-serviceworker.js');
  await navigator.serviceWorker.ready;
  // Reload once so the page comes back through the service worker.
  if (!sessionStorage.getItem(RELOAD_FLAG)) {
    sessionStorage.setItem(RELOAD_FLAG, '1');
    window.location.reload();
    return new Promise<boolean>(() => {}); // page is reloading
  }
  return false;
}

function showProblem(message: string, title = "Web preview can't start") {
  document.body.innerHTML = `
    <div style="font-family: system-ui, sans-serif; padding: 32px; max-width: 520px; color: #141210;">
      <h2>${title}</h2>
      <p>${message}</p>
    </div>`;
}

const startApp = () => openDatabaseAsync('warmup.db').then(() => import('expo-router/entry'));

/** Starts the app in this tab, unless another tab already has the database open. */
function startWhenOnlyTab(): Promise<unknown> {
  if (!navigator.locks) return startApp();
  return navigator.locks.request(TAB_LOCK, { ifAvailable: true }, async (lock) => {
    if (!lock) {
      showProblem(
        'Close the other DayBook tab (or window) and this one starts by itself. ' +
          'The browser lets only one tab use the database at a time.',
        'DayBook is already open in another tab',
      );
      // Wait until the other tab closes, then reload into a clean start.
      void navigator.locks.request(TAB_LOCK, () => window.location.reload());
      return;
    }
    await startApp();
    // Keep the lock for as long as this tab is open.
    return new Promise<never>(() => {});
  });
}

ensureCrossOriginIsolated()
  .then((isolated) => {
    console.log(`[Daybook web preview v4] ${diagnostics()}`);
    if (!isolated || !hasSharedMemory()) {
      showProblem(
        'This browser blocked the local database. Open the preview at <b>http://localhost:8081</b> ' +
          '(not a 10.x or 192.168.x network address) in Chrome or Edge, then reload the page normally ' +
          '(F5, not Ctrl+Shift+R).<br><br><small style="color:#6E655C">Details for Claude: ' +
          diagnostics() +
          '</small>',
      );
      return;
    }
    void startWhenOnlyTab().catch(onStartError);
  })
  .catch(onStartError);

function onStartError(e: unknown) {
  console.error(e);
  showProblem(`Something went wrong while starting: ${String(e)}`);
}
