const storageKey = 'fanqie.tab';
let tabId: Promise<string> | undefined;

// crypto.randomUUID is only available in secure contexts (HTTPS or localhost).
// Plain-HTTP LAN/public deployments still need a per-tab identifier.
function newTabId(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  if (typeof crypto !== 'undefined' && typeof crypto.getRandomValues === 'function') {
    const bytes = crypto.getRandomValues(new Uint8Array(16));
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('');
    return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
  }
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (char) => {
    const value = (Math.random() * 16) | 0;
    const digit = char === 'x' ? value : (value & 0x3) | 0x8;
    return digit.toString(16);
  });
}

export function currentTabId(): Promise<string> {
  tabId ??= Promise.resolve().then(() => {
    const stored = sessionStorage.getItem(storageKey) ?? newTabId();
    sessionStorage.setItem(storageKey, stored);
    return navigator.locks ? claimTab(stored) : stored;
  });
  return tabId;
}

function claimTab(id: string): Promise<string> {
  return new Promise((resolve, reject) => {
    void navigator.locks.request(`fanqie-tab:${id}`, { ifAvailable: true }, lock => {
      if (!lock) {
        claimTab(newTabId()).then(resolve, reject);
        return;
      }
      sessionStorage.setItem(storageKey, id);
      resolve(id);
      // Duplicated tabs inherit sessionStorage; only one live page may own its ID.
      return new Promise<void>(release => {
        window.addEventListener('pagehide', () => { tabId = undefined; release(); }, { once: true });
      });
    }).catch(reject);
  });
}
