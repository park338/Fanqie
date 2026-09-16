import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, expect, it, vi } from 'vitest';
import StudyRoom from '../src/StudyRoom';
import { currentTabId } from '../src/tabSession';

const connection = vi.hoisted(() => ({
  url: '',
  subscriptions: [] as Array<{ destination: string; callback: (frame: { body: string }) => void; unsubscribed: boolean }>
}));
vi.mock('@stomp/stompjs', () => ({ Client: class {
  brokerURL = '';
  connected = false;
  constructor(private options: { beforeConnect: () => Promise<void>; onConnect?: () => void }) {}
  async activate() {
    await this.options.beforeConnect();
    connection.url = this.brokerURL;
    this.connected = true;
    this.options.onConnect?.();
  }
  subscribe(destination: string, callback: (frame: { body: string }) => void) {
    const subscription = { destination, callback, unsubscribed: false };
    connection.subscriptions.push(subscription);
    return { unsubscribe: () => { subscription.unsubscribed = true; } };
  }
  deactivate() { this.connected = false; return Promise.resolve(); }
} }));
afterEach(() => {
  vi.unstubAllGlobals();
  connection.url = '';
  connection.subscriptions.length = 0;
});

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
  expect(screen.getByRole('heading', { name: '环境音' })).toBeInTheDocument();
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

it('lists study rooms and lets a student join a room', async () => {
  const rooms = [
    { id: 1, roomKey: 'default', name: '公共自习室', memberCount: 1, joined: true },
    { id: 9, roomKey: 'math', name: '数学冲刺', memberCount: 3, joined: false }
  ];
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    if (url === '/api/study/rooms' && !init?.method) return Promise.resolve(new Response(JSON.stringify(rooms), { status: 200 }));
    if (url === '/api/study/room') return Promise.resolve(new Response(JSON.stringify({ id: 1, roomKey: 'default', name: '公共自习室', memberCount: 1 }), { status: 200 }));
    if (url === '/api/study/rooms/9/join') {
      rooms[1] = { ...rooms[1], joined: true, memberCount: 4 };
      return Promise.resolve(new Response(JSON.stringify(rooms[1]), { status: 200 }));
    }
    if (url === '/api/study/rooms/9') return Promise.resolve(new Response(JSON.stringify(rooms[1]), { status: 200 }));
    if (url === '/api/study/rooms/9/messages') return Promise.resolve(new Response('[]', { status: 200 }));
    if (url === '/api/study/rooms/9/online') return Promise.resolve(new Response('[]', { status: 200 }));
    if (url === '/api/study/online') return Promise.resolve(new Response('[]', { status: 200 }));
    if (url === '/api/study/conversations') return Promise.resolve(new Response('[]', { status: 200 }));
    if (url === '/api/study/messages') return Promise.resolve(new Response('[]', { status: 200 }));
    return Promise.resolve(new Response('[]', { status: 200 }));
  });
  vi.stubGlobal('fetch', fetchMock);

  render(<StudyRoom user={{ id: 1, username: 'me', nickname: '我' }} />);
  const user = userEvent.setup();

  await screen.findByRole('button', { name: /数学冲刺/ });
  await user.click(screen.getByRole('button', { name: '加入数学冲刺' }));

  await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/study/rooms/9/join', expect.objectContaining({ method: 'POST' })));
  expect(await screen.findByRole('heading', { name: '数学冲刺' })).toBeInTheDocument();
});

it('creates a study room and enters it', async () => {
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    if (url === '/api/study/room') {
      return Promise.resolve(new Response(JSON.stringify({ id: 1, roomKey: 'default', name: '公共自习室', memberCount: 1 }), { status: 200 }));
    }
    if (url === '/api/study/rooms' && init?.method === 'POST') {
      return Promise.resolve(new Response(JSON.stringify({ id: 12, roomKey: 'english', name: '考研英语', memberCount: 1, joined: true }), { status: 201 }));
    }
    if (url === '/api/study/rooms') {
      return Promise.resolve(new Response(JSON.stringify([{ id: 1, roomKey: 'default', name: '公共自习室', memberCount: 1, joined: true }]), { status: 200 }));
    }
    if (url === '/api/study/rooms/12/messages' || url === '/api/study/rooms/12/online') {
      return Promise.resolve(new Response('[]', { status: 200 }));
    }
    if (url === '/api/study/messages' || url === '/api/study/online' || url === '/api/study/conversations') {
      return Promise.resolve(new Response('[]', { status: 200 }));
    }
    return Promise.resolve(new Response('[]', { status: 200 }));
  });
  vi.stubGlobal('fetch', fetchMock);

  render(<StudyRoom user={{ id: 1, username: 'me', nickname: '我' }} />);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: '创建自习室' }));
  await user.type(screen.getByLabelText('自习室名称'), '考研英语');
  await user.click(screen.getByRole('button', { name: /^创建$/ }));

  await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/study/rooms', expect.objectContaining({
    method: 'POST',
    body: JSON.stringify({ name: '考研英语' })
  })));
  expect(await screen.findByRole('heading', { name: '考研英语' })).toBeInTheDocument();
});

it('leaves a dynamic room and returns to the public room', async () => {
  const dynamic = { id: 9, roomKey: 'math', name: '数学冲刺', memberCount: 3, joined: true };
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    if (url === '/api/study/room') {
      return Promise.resolve(new Response(JSON.stringify({ id: 1, roomKey: 'default', name: '公共自习室', memberCount: 1 }), { status: 200 }));
    }
    if (url === '/api/study/rooms/9/join' && init?.method === 'DELETE') {
      return Promise.resolve(new Response(JSON.stringify({ ...dynamic, memberCount: 2, joined: false }), { status: 200 }));
    }
    if (url === '/api/study/rooms') {
      return Promise.resolve(new Response(JSON.stringify([
        { id: 1, roomKey: 'default', name: '公共自习室', memberCount: 1, joined: true },
        dynamic
      ]), { status: 200 }));
    }
    if (url === '/api/study/rooms/9/messages' || url === '/api/study/rooms/9/online') {
      return Promise.resolve(new Response('[]', { status: 200 }));
    }
    if (url === '/api/study/messages' || url === '/api/study/online' || url === '/api/study/conversations') {
      return Promise.resolve(new Response('[]', { status: 200 }));
    }
    return Promise.resolve(new Response('[]', { status: 200 }));
  });
  vi.stubGlobal('fetch', fetchMock);

  render(<StudyRoom user={{ id: 1, username: 'me', nickname: '我' }} />);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: '进入数学冲刺' }));
  await screen.findByRole('heading', { name: '数学冲刺' });
  await user.click(screen.getByRole('button', { name: '退出自习室' }));

  await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/study/rooms/9/join', expect.objectContaining({ method: 'DELETE' })));
  expect(await screen.findByRole('heading', { name: '公共自习室' })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: '加入数学冲刺' })).toBeInTheDocument();
});

it('keeps room history and sends messages to the selected room only', async () => {
  const rooms = [
    { id: 1, roomKey: 'default', name: '公共自习室', memberCount: 1, joined: true },
    { id: 9, roomKey: 'math', name: '数学冲刺', memberCount: 2, joined: true },
    { id: 10, roomKey: 'english', name: '英语阅读', memberCount: 2, joined: true }
  ];
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    if (url === '/api/study/room') {
      return Promise.resolve(new Response(JSON.stringify(rooms[0]), { status: 200 }));
    }
    if (url === '/api/study/rooms') {
      return Promise.resolve(new Response(JSON.stringify(rooms), { status: 200 }));
    }
    if (url.endsWith('/messages') && init?.method === 'POST') {
      return Promise.resolve(new Response(JSON.stringify({ id: 99, senderId: 1, senderName: '我', content: '开始刷题', messageType: 'TEXT', createdAt: '2026-01-01T10:00:00', conversationId: null }), { status: 201 }));
    }
    if (url === '/api/study/rooms/9/messages') {
      return Promise.resolve(new Response(JSON.stringify([{ id: 91, senderId: 2, senderName: '小明', content: '数学历史', messageType: 'TEXT', createdAt: '2026-01-01T09:00:00', conversationId: null }]), { status: 200 }));
    }
    if (url === '/api/study/rooms/10/messages') {
      return Promise.resolve(new Response(JSON.stringify([{ id: 101, senderId: 3, senderName: '小红', content: '英语历史', messageType: 'TEXT', createdAt: '2026-01-01T09:00:00', conversationId: null }]), { status: 200 }));
    }
    if (url.endsWith('/online') || url === '/api/study/online' || url === '/api/study/conversations') {
      return Promise.resolve(new Response('[]', { status: 200 }));
    }
    return Promise.resolve(new Response('[]', { status: 200 }));
  });
  vi.stubGlobal('fetch', fetchMock);

  render(<StudyRoom user={{ id: 1, username: 'me', nickname: '我' }} />);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: '进入数学冲刺' }));
  expect(await screen.findByText('数学历史')).toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: '进入英语阅读' }));
  expect(await screen.findByText('英语历史')).toBeInTheDocument();
  expect(screen.queryByText('数学历史')).not.toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: '进入数学冲刺' }));
  expect(await screen.findByText('数学历史')).toBeInTheDocument();
  expect(screen.queryByText('英语历史')).not.toBeInTheDocument();

  await user.type(screen.getByLabelText('消息'), '开始刷题');
  await user.click(screen.getByRole('button', { name: '发送消息' }));
  await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/study/rooms/9/messages', expect.objectContaining({
    method: 'POST',
    body: JSON.stringify({ content: '开始刷题', messageType: 'TEXT' })
  })));
});

it('subscribes to joined room topics and unsubscribes after leaving', async () => {
  const dynamic = { id: 9, roomKey: 'math', name: '数学冲刺', memberCount: 2, joined: true };
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    if (url === '/api/study/room') {
      return Promise.resolve(new Response(JSON.stringify({ id: 1, roomKey: 'default', name: '公共自习室', memberCount: 1 }), { status: 200 }));
    }
    if (url === '/api/study/rooms/9/join' && init?.method === 'DELETE') {
      return Promise.resolve(new Response(JSON.stringify({ ...dynamic, memberCount: 1, joined: false }), { status: 200 }));
    }
    if (url === '/api/study/rooms') {
      return Promise.resolve(new Response(JSON.stringify([
        { id: 1, roomKey: 'default', name: '公共自习室', memberCount: 1, joined: true },
        dynamic
      ]), { status: 200 }));
    }
    if (url === '/api/study/rooms/9/messages' || url === '/api/study/rooms/9/online') {
      return Promise.resolve(new Response('[]', { status: 200 }));
    }
    if (url === '/api/study/messages' || url === '/api/study/online' || url === '/api/study/conversations') {
      return Promise.resolve(new Response('[]', { status: 200 }));
    }
    return Promise.resolve(new Response('[]', { status: 200 }));
  });
  vi.stubGlobal('fetch', fetchMock);

  render(<StudyRoom user={{ id: 1, username: 'me', nickname: '我' }} />);
  const user = userEvent.setup();
  await waitFor(() => expect(connection.subscriptions.map(item => item.destination)).toEqual(expect.arrayContaining([
    '/topic/rooms/1/messages',
    '/topic/rooms/9/messages',
    '/user/queue/private-messages'
  ])));

  const roomSubscription = connection.subscriptions.find(item => item.destination === '/topic/rooms/9/messages');
  roomSubscription?.callback({ body: JSON.stringify({ id: 88, senderId: 2, senderName: '小明', content: '实时消息', messageType: 'TEXT', createdAt: '2026-01-01T10:00:00', conversationId: null }) });
  await user.click(screen.getByRole('button', { name: '进入数学冲刺' }));
  expect(await screen.findByText('实时消息')).toBeInTheDocument();

  await user.click(screen.getByRole('button', { name: '退出自习室' }));
  await waitFor(() => expect(roomSubscription?.unsubscribed).toBe(true));
});

it('shows creator controls and disables a room from the room list', async () => {
  const rooms = [
    { id: 1, roomKey: 'default', name: '公共自习室', memberCount: 1, joined: true, disabled: false, manageable: false },
    { id: 9, roomKey: 'math', name: '数学冲刺', memberCount: 1, joined: true, disabled: false, manageable: true }
  ];
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    if (url === '/api/study/room') {
      return Promise.resolve(new Response(JSON.stringify(rooms[0]), { status: 200 }));
    }
    if (url === '/api/study/rooms' && !init?.method) {
      return Promise.resolve(new Response(JSON.stringify(rooms), { status: 200 }));
    }
    if (url === '/api/study/rooms/9/disable') {
      rooms[1] = { ...rooms[1], disabled: true };
      return Promise.resolve(new Response(JSON.stringify(rooms[1]), { status: 200 }));
    }
    if (url === '/api/study/rooms/9/enable') {
      rooms[1] = { ...rooms[1], disabled: false };
      return Promise.resolve(new Response(JSON.stringify(rooms[1]), { status: 200 }));
    }
    if (url === '/api/study/rooms/9/messages' || url === '/api/study/rooms/9/online') {
      return Promise.resolve(new Response('[]', { status: 200 }));
    }
    if (url === '/api/study/messages' || url === '/api/study/online' || url === '/api/study/conversations') {
      return Promise.resolve(new Response('[]', { status: 200 }));
    }
    return Promise.resolve(new Response('[]', { status: 200 }));
  });
  vi.stubGlobal('fetch', fetchMock);

  render(<StudyRoom user={{ id: 1, username: 'owner', nickname: '房主' }} />);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: '进入数学冲刺' }));
  expect(screen.getByRole('button', { name: '禁用自习室' })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: '删除数学冲刺' })).toBeInTheDocument();

  await user.click(screen.getByRole('button', { name: '禁用自习室' }));
  await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/study/rooms/9/disable', expect.objectContaining({ method: 'POST' })));
  expect(await screen.findByRole('heading', { name: '公共自习室' })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: '启用自习室' })).toBeInTheDocument();

  await user.click(screen.getByRole('button', { name: '启用自习室' }));
  await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/study/rooms/9/enable', expect.objectContaining({ method: 'POST' })));
  expect(screen.getByRole('button', { name: '禁用自习室' })).toBeInTheDocument();
});

it('deletes a room and returns to the public room when it is active', async () => {
  const rooms = [
    { id: 1, roomKey: 'default', name: '公共自习室', memberCount: 1, joined: true, disabled: false, manageable: false },
    { id: 9, roomKey: 'math', name: '数学冲刺', memberCount: 1, joined: true, disabled: false, manageable: true }
  ];
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    if (url === '/api/study/room') {
      return Promise.resolve(new Response(JSON.stringify(rooms[0]), { status: 200 }));
    }
    if (url === '/api/study/rooms' && !init?.method) {
      return Promise.resolve(new Response(JSON.stringify(rooms), { status: 200 }));
    }
    if (url === '/api/study/rooms/9' && init?.method === 'DELETE') {
      rooms.splice(1, 1);
      return Promise.resolve(new Response(null, { status: 204 }));
    }
    if (url === '/api/study/rooms/9/messages' || url === '/api/study/rooms/9/online') {
      return Promise.resolve(new Response('[]', { status: 200 }));
    }
    if (url === '/api/study/messages' || url === '/api/study/online' || url === '/api/study/conversations') {
      return Promise.resolve(new Response('[]', { status: 200 }));
    }
    return Promise.resolve(new Response('[]', { status: 200 }));
  });
  vi.stubGlobal('fetch', fetchMock);

  render(<StudyRoom user={{ id: 1, username: 'owner', nickname: '房主' }} />);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: '进入数学冲刺' }));
  await user.click(screen.getByRole('button', { name: '删除数学冲刺' }));

  await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/study/rooms/9', expect.objectContaining({ method: 'DELETE' })));
  expect(await screen.findByRole('heading', { name: '公共自习室' })).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /数学冲刺/ })).not.toBeInTheDocument();
});
