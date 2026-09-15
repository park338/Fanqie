import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, expect, it, vi } from 'vitest';
import StudyRoom from '../src/StudyRoom';
import { currentTabId } from '../src/tabSession';

const connection = vi.hoisted(() => ({ url: '' }));
vi.mock('@stomp/stompjs', () => ({ Client: class {
  brokerURL = '';
  constructor(private options: { beforeConnect: () => Promise<void> }) {}
  async activate() { await this.options.beforeConnect(); connection.url = this.brokerURL; }
  deactivate() { return Promise.resolve(); }
} }));
afterEach(() => vi.unstubAllGlobals());

it('opens a private conversation, sends emoji, and retains a failed message for retry', async () => {
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    let value: unknown = [];
    if (url === '/api/study/room') value = { id: 1, name: '公共自习室', memberCount: 2 };
    if (url === '/api/study/online') value = [{ id: 2, nickname: '小明', username: 'xiaoming' }];
    if (url === '/api/study/conversations' && init?.method === 'POST') value = { id: 7, peerId: 2, peerName: '小明' };
    if (url.endsWith('/messages') && init?.method === 'POST') return Promise.resolve(new Response('{"message":"发送失败"}', { status: 503 }));
    return Promise.resolve(new Response(JSON.stringify(value), { status: 200 }));
  });
  vi.stubGlobal('fetch', fetchMock);
  render(<StudyRoom user={{ id: 1, username: 'me', nickname: '我' }} />);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: '私聊 小明' }));
  await screen.findByRole('heading', { name: '小明' });
  const tab = await currentTabId();
  await waitFor(() => expect(new URL(connection.url).searchParams.get('tab')).toBe(tab));
  expect(new Headers(fetchMock.mock.calls[0][1]?.headers).get('X-Fanqie-Tab')).toBe(tab);
  await user.click(screen.getByRole('button', { name: '表情' }));
  await user.click(screen.getByRole('button', { name: '加油' }));
  await user.click(screen.getByRole('button', { name: '发送消息' }));
  await screen.findByRole('alert');
  expect(screen.getByLabelText('消息')).toHaveValue('💪');
  await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/study/conversations/7/messages', expect.objectContaining({ method: 'POST', body: JSON.stringify({ content: '💪', messageType: 'EMOJI' }) })));
});
