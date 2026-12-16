import { afterEach, expect, it, vi } from 'vitest';

afterEach(() => { window.dispatchEvent(new Event('pagehide')); vi.unstubAllGlobals(); sessionStorage.clear(); vi.resetModules(); });

it('uses one tab identity across requests and reloads, and a different identity in a new tab', async () => {
  vi.stubGlobal('navigator', { locks: undefined });
  sessionStorage.clear();
  const fetchMock = vi.fn((_url: string, _init?: RequestInit) => Promise.resolve(new Response('{}')));
  vi.stubGlobal('fetch', fetchMock);
  let { request } = await import('../src/api');
  await request('/api/auth/me');
  const first = new Headers(fetchMock.mock.calls[0][1]?.headers).get('X-Fanqie-Tab');
  expect(first).toMatch(/^[0-9a-f-]{36}$/);
  await request('/api/tasks', { headers: new Headers({ 'X-Request-Id': 'example' }) });
  expect(new Headers(fetchMock.mock.calls[1][1]?.headers).get('X-Fanqie-Tab')).toBe(first);
  expect(new Headers(fetchMock.mock.calls[1][1]?.headers).get('X-Request-Id')).toBe('example');
  vi.resetModules();
  ({ request } = await import('../src/api'));
  await request('/api/auth/me');
  expect(new Headers(fetchMock.mock.calls[2][1]?.headers).get('X-Fanqie-Tab')).toBe(first);
  sessionStorage.clear();
  vi.resetModules();
  ({ request } = await import('../src/api'));
  await request('/api/auth/me');
  expect(new Headers(fetchMock.mock.calls[3][1]?.headers).get('X-Fanqie-Tab')).not.toBe(first);
});

it('still creates a tab identity when randomUUID is missing in an insecure HTTP context', async () => {
  vi.stubGlobal('navigator', { locks: undefined });
  vi.stubGlobal('crypto', {
    getRandomValues: (target: Uint8Array) => {
      for (let i = 0; i < target.length; i += 1) target[i] = (i * 37 + 11) & 0xff;
      return target;
    }
  });
  const fetchMock = vi.fn((_url: string, _init?: RequestInit) => Promise.resolve(new Response('{}')));
  vi.stubGlobal('fetch', fetchMock);
  const { request } = await import('../src/api');
  await request('/api/auth/me');
  const tabHeader = new Headers(fetchMock.mock.calls[0][1]?.headers).get('X-Fanqie-Tab');
  expect(tabHeader).toMatch(/^[0-9a-f-]{36}$/);
  expect(sessionStorage.getItem('fanqie.tab')).toBe(tabHeader);
});

it('gives a duplicated tab its own identity when the original tab still owns the stored identity', async () => {
  const held = new Set<string>();
  vi.stubGlobal('navigator', { locks: { request: async (name: string, _options: unknown, callback: (lock: object | null) => Promise<void> | void) => {
    if (held.has(name)) return callback(null);
    held.add(name);
    try { await callback({ name }); } finally { held.delete(name); }
  } } });
  const fetchMock = vi.fn((_url: string, _init?: RequestInit) => Promise.resolve(new Response('{}')));
  vi.stubGlobal('fetch', fetchMock);
  let { api } = await import('../src/api');
  await api.me();
  const original = new Headers(fetchMock.mock.calls[0][1]?.headers).get('X-Fanqie-Tab');
  // A duplicated tab copies sessionStorage but has a separate JavaScript context.
  vi.resetModules();
  ({ api } = await import('../src/api'));
  await api.me();
  const duplicate = new Headers(fetchMock.mock.calls[1][1]?.headers).get('X-Fanqie-Tab');
  expect(duplicate).toMatch(/^[0-9a-f-]{36}$/);
  expect(duplicate).not.toBe(original);
});

it('serializes simultaneous logins so a second session cookie cannot replace the first login', async () => {
  let pending = Promise.resolve();
  vi.stubGlobal('navigator', { locks: { request: (_name: string, optionsOrCallback: unknown, callback?: (lock: object) => Promise<void>) => {
    if (callback) return callback({});
    const next = pending.then(optionsOrCallback as () => Promise<void>);
    pending = next.catch(() => {});
    return next;
  } } });
  let finishFirst!: (value: Response) => void;
  const fetchMock = vi.fn((_url: string, _init?: RequestInit) => Promise.resolve(new Response('{}')))
    .mockImplementationOnce(() => new Promise<Response>(resolve => { finishFirst = resolve; }));
  vi.stubGlobal('fetch', fetchMock);
  const { api } = await import('../src/api');
  const first = api.login({ username: 'alice', password: 'password123' });
  await vi.waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(1));
  const second = api.login({ username: 'bob', password: 'password123' });
  await new Promise(resolve => setTimeout(resolve, 10));
  const beforeFirstFinished = fetchMock.mock.calls.length;
  finishFirst(new Response('{}'));
  await Promise.all([first, second]);
  expect(beforeFirstFinished).toBe(1);
  expect(fetchMock).toHaveBeenCalledTimes(2);
});
