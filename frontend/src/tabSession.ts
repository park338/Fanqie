const storageKey = 'fanqie.tab';
let tabId: Promise<string> | undefined;

export function currentTabId(): Promise<string> {
  tabId ??= Promise.resolve().then(() => {
    const stored = sessionStorage.getItem(storageKey) ?? crypto.randomUUID();
    sessionStorage.setItem(storageKey, stored);
    return navigator.locks ? claimTab(stored) : stored;
  });
  return tabId;
}

function claimTab(id: string): Promise<string> {
  return new Promise((resolve, reject) => {
    void navigator.locks.request(`fanqie-tab:${id}`, { ifAvailable: true }, lock => {
      if (!lock) {
        claimTab(crypto.randomUUID()).then(resolve, reject);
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
