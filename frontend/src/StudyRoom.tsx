import { type FormEvent, useEffect, useRef, useState } from 'react';
import { Client } from '@stomp/stompjs';
import {
  ArrowDown,
  Loader2,
  LogOut,
  MessageCircle,
  Plus,
  Power,
  Send,
  Smile,
  Trash2,
  Users,
  Wifi,
  WifiOff,
  X
} from 'lucide-react';
import { api, ApiError } from './api';
import AmbientSound from './AmbientSound';
import { studyApi } from './studyApi';
import { currentTabId } from './tabSession';
import type {
  Conversation,
  StudyMessage,
  StudyRoomInfo,
  StudyRoomSummary,
  StudyUser
} from './studyApi';
import type { AuthUser } from './types';
import './study.css';

const emojis = [['👍', '赞'], ['💪', '加油'], ['😊', '微笑'], ['🎉', '庆祝'], ['🍅', '番茄'], ['📚', '学习'], ['☕', '休息'], ['❤️', '爱心']];
const roomMessageKey = (id: number) => `room:${id}`;
const privateMessageKey = (id: number) => `private:${id}`;
const merge = (left: StudyMessage[], right: StudyMessage[]) =>
  [...new Map([...left, ...right].map(message => [message.id, message])).values()].sort((a, b) => a.id - b.id);

export default function StudyRoom({ user }: { user: AuthUser }) {
  const [defaultRoom, setDefaultRoom] = useState<StudyRoomInfo | null>(null);
  const [rooms, setRooms] = useState<StudyRoomSummary[]>([]);
  const [selectedRoomId, setSelectedRoomId] = useState<number | null>(null);
  const [online, setOnline] = useState<StudyUser[]>([]);
  const [conversations, setConversations] = useState<Conversation[]>([]);
  const [selected, setSelected] = useState<Conversation | null>(null);
  const [messages, setMessages] = useState<Record<string, StudyMessage[]>>({});
  const [drafts, setDrafts] = useState<Record<string, string>>({});
  const [unread, setUnread] = useState<Record<string, number>>({});
  const [connected, setConnected] = useState(false);
  const [loading, setLoading] = useState(true);
  const [sending, setSending] = useState(false);
  const [opening, setOpening] = useState<number | null>(null);
  const [roomAction, setRoomAction] = useState<{
    id: number;
    kind: 'join' | 'leave' | 'disable' | 'enable' | 'delete';
  } | null>(null);
  const [creating, setCreating] = useState(false);
  const [createOpen, setCreateOpen] = useState(false);
  const [newRoomName, setNewRoomName] = useState('');
  const [error, setError] = useState('');
  const [picker, setPicker] = useState(false);
  const [newBelow, setNewBelow] = useState(false);
  const list = useRef<HTMLDivElement>(null);
  const input = useRef<HTMLTextAreaElement>(null);
  const mounted = useRef(true);
  const nearBottom = useRef(true);
  const defaultRoomRef = useRef<StudyRoomInfo | null>(null);
  const roomsRef = useRef<StudyRoomSummary[]>([]);
  const selectedRoomRef = useRef<number | null>(null);
  const selectedConversationRef = useRef<Conversation | null>(null);
  const selectedKeyRef = useRef('');
  const clientRef = useRef<Client | null>(null);
  const roomSubscriptions = useRef<Record<number, { unsubscribe: () => void }>>({});
  const privateSubscription = useRef<{ unsubscribe: () => void } | null>(null);
  const subscribeRoomRef = useRef<(roomId: number) => void>(() => undefined);
  const unsubscribeRoomRef = useRef<(roomId: number) => void>(() => undefined);
  const loadVersion = useRef(0);

  const activeRoom = selectedRoomId === null
    ? null
    : rooms.find(room => room.id === selectedRoomId)
      ?? (defaultRoom?.id === selectedRoomId
        ? { ...defaultRoom, joined: true, disabled: false, manageable: false }
        : null);
  const channel = selected
    ? privateMessageKey(selected.id)
    : selectedRoomId === null ? 'room:pending' : roomMessageKey(selectedRoomId);
  const draft = drafts[channel] ?? '';
  const visibleMessages = messages[channel] ?? [];

  function replaceRooms(next: StudyRoomSummary[]) {
    roomsRef.current = next;
    setRooms(next);
  }

  function updateRoom(nextRoom: StudyRoomSummary) {
    const exists = roomsRef.current.some(room => room.id === nextRoom.id);
    replaceRooms(exists
      ? roomsRef.current.map(room => room.id === nextRoom.id ? nextRoom : room)
      : [nextRoom, ...roomsRef.current]);
  }

  function roomById(roomId: number) {
    return roomsRef.current.find(room => room.id === roomId)
      ?? (defaultRoomRef.current?.id === roomId
        ? { ...defaultRoomRef.current, joined: true, disabled: false, manageable: false }
        : undefined);
  }

  function isDefaultRoom(room: StudyRoomInfo | StudyRoomSummary | undefined) {
    return room?.roomKey === 'default' || room?.id === defaultRoomRef.current?.id;
  }

  function roomApiId(roomId: number) {
    return isDefaultRoom(roomById(roomId)) ? null : roomId;
  }

  function put(incoming: StudyMessage[], key: string) {
    if (!mounted.current) return;
    setMessages(values => ({ ...values, [key]: merge(values[key] ?? [], incoming) }));
  }

  async function roomHistory(roomId: number) {
    put(await studyApi.roomHistory(roomApiId(roomId)), roomMessageKey(roomId));
  }

  async function privateHistory(conversationId: number) {
    put(await studyApi.privateHistory(conversationId), privateMessageKey(conversationId));
  }

  async function refreshPeople(roomId = selectedRoomRef.current) {
    const requestedRoom = roomId === null ? undefined : roomById(roomId);
    const peopleRoom = requestedRoom?.joined && !requestedRoom.disabled ? requestedRoom : fallbackRoom();
    const [people, chats] = await Promise.all([
      studyApi.online(peopleRoom ? roomApiId(peopleRoom.id) : null),
      studyApi.conversations()
    ]);
    if (mounted.current) {
      setOnline(people);
      setConversations(chats);
    }
  }

  function loadRoom(roomId: number) {
    const version = ++loadVersion.current;
    setLoading(true);
    void Promise.all([roomHistory(roomId), refreshPeople(roomId)])
      .catch(err => { if (mounted.current && version === loadVersion.current) setError((err as Error).message); })
      .finally(() => { if (mounted.current && version === loadVersion.current) setLoading(false); });
  }

  function loadConversation(conversationId: number) {
    const version = ++loadVersion.current;
    setLoading(true);
    void privateHistory(conversationId)
      .catch(err => { if (mounted.current && version === loadVersion.current) setError((err as Error).message); })
      .finally(() => { if (mounted.current && version === loadVersion.current) setLoading(false); });
  }

  function showRoom(roomId: number, roomOverride?: StudyRoomSummary) {
    const room = roomOverride ?? roomById(roomId);
    if (!room?.joined || room.disabled) return;
    const key = roomMessageKey(roomId);
    selectedRoomRef.current = roomId;
    selectedConversationRef.current = null;
    selectedKeyRef.current = key;
    setSelectedRoomId(roomId);
    setSelected(null);
    setUnread(counts => ({ ...counts, [key]: 0 }));
    setError('');
    setPicker(false);
    nearBottom.current = true;
    loadRoom(roomId);
    input.current?.focus();
  }

  function showConversation(value: Conversation) {
    const key = privateMessageKey(value.id);
    selectedConversationRef.current = value;
    selectedKeyRef.current = key;
    setSelected(value);
    setUnread(counts => ({ ...counts, [key]: 0 }));
    setError('');
    setPicker(false);
    nearBottom.current = true;
    loadConversation(value.id);
    input.current?.focus();
  }

  function reloadSelected() {
    const conversation = selectedConversationRef.current;
    const roomId = selectedRoomRef.current;
    if (conversation) loadConversation(conversation.id);
    else if (roomId !== null) loadRoom(roomId);
  }

  useEffect(() => {
    mounted.current = true;
    let live = true;
    const fail = (err: Error) => { if (live) setError(err.message); };
    const receiveRoom = (roomId: number, value: StudyMessage) => {
      if (!live || !roomsRef.current.some(room => room.id === roomId && room.joined && !room.disabled)) return;
      const key = roomMessageKey(roomId);
      put([value], key);
      if (value.senderId !== user.id && selectedKeyRef.current !== key) {
        setUnread(counts => ({ ...counts, [key]: (counts[key] ?? 0) + 1 }));
      }
    };
    const receivePrivate = (value: StudyMessage) => {
      if (!live || value.conversationId === null) return;
      const key = privateMessageKey(value.conversationId);
      put([value], key);
      if (value.senderId !== user.id && selectedKeyRef.current !== key) {
        setUnread(counts => ({ ...counts, [key]: (counts[key] ?? 0) + 1 }));
      }
      void refreshPeople().catch(fail);
    };
    const clearSubscriptions = () => {
      Object.values(roomSubscriptions.current).forEach(subscription => subscription.unsubscribe());
      roomSubscriptions.current = {};
      privateSubscription.current?.unsubscribe();
      privateSubscription.current = null;
    };
    const client = new Client({
      beforeConnect: async () => {
        const tab = await currentTabId();
        client.brokerURL = `${window.location.protocol === 'https:' ? 'wss:' : 'ws:'}//${window.location.host}/ws?tab=${encodeURIComponent(tab)}`;
      },
      reconnectDelay: 3000,
      heartbeatIncoming: 0,
      heartbeatOutgoing: 10000,
      onConnect: () => {
        if (!live) return;
        setConnected(true);
        privateSubscription.current = client.subscribe('/user/queue/private-messages', frame => {
          receivePrivate(JSON.parse(frame.body) as StudyMessage);
        });
        roomsRef.current.filter(room => room.joined && !room.disabled).forEach(room => subscribeRoomRef.current(room.id));
        reloadSelected();
      },
      onWebSocketClose: () => {
        if (!live) return;
        setConnected(false);
        clearSubscriptions();
        void api.me().catch(err => {
          if (live && err instanceof ApiError && err.status === 401) {
            window.dispatchEvent(new Event('fanqie:unauthorized'));
          }
        });
      },
      onStompError: () => {
        if (live) {
          setConnected(false);
          setError('实时连接中断，正在重连');
        }
      }
    });
    clientRef.current = client;
    subscribeRoomRef.current = roomId => {
      if (!client.connected || roomSubscriptions.current[roomId]) return;
      roomSubscriptions.current[roomId] = client.subscribe(
        `/topic/rooms/${roomId}/messages`,
        frame => receiveRoom(roomId, JSON.parse(frame.body) as StudyMessage)
      );
    };
    unsubscribeRoomRef.current = roomId => {
      roomSubscriptions.current[roomId]?.unsubscribe();
      delete roomSubscriptions.current[roomId];
    };

    void Promise.all([studyApi.room(), studyApi.rooms(), studyApi.conversations()])
      .then(async ([room, roomList, chats]) => {
        if (!live) return;
        const fallback: StudyRoomSummary = { ...room, joined: true, disabled: false, manageable: false };
        const normalized = roomList.some(item => item.id === room.id)
          ? roomList.map(item => item.id === room.id ? { ...item, ...room, joined: true } : item)
          : [fallback, ...roomList];
        defaultRoomRef.current = room;
        setDefaultRoom(room);
        replaceRooms(normalized);
        setConversations(chats);
        const initialRoom = normalized.find(item => item.roomKey === 'default') ?? normalized.find(item => item.joined && !item.disabled) ?? fallback;
        selectedRoomRef.current = initialRoom.id;
        selectedKeyRef.current = roomMessageKey(initialRoom.id);
        setSelectedRoomId(initialRoom.id);
        await Promise.all([roomHistory(initialRoom.id), refreshPeople(initialRoom.id)]);
        if (live) client.activate();
      })
      .catch(fail)
      .finally(() => { if (live) setLoading(false); });

    const interval = window.setInterval(() => {
      void refreshPeople().catch(fail);
      if (!client.connected) {
        const conversation = selectedConversationRef.current;
        const roomId = selectedRoomRef.current;
        if (conversation) void privateHistory(conversation.id).catch(fail);
        else if (roomId !== null) void roomHistory(roomId).catch(fail);
      }
    }, 10000);

    return () => {
      live = false;
      mounted.current = false;
      window.clearInterval(interval);
      clearSubscriptions();
      subscribeRoomRef.current = () => undefined;
      unsubscribeRoomRef.current = () => undefined;
      clientRef.current = null;
      void client.deactivate();
    };
  }, [user.id]);

  useEffect(() => {
    if (nearBottom.current && list.current) {
      list.current.scrollTop = list.current.scrollHeight;
      setNewBelow(false);
    } else {
      setNewBelow(true);
    }
  }, [visibleMessages]);

  async function joinRoom(roomId: number) {
    const room = roomById(roomId);
    if (room?.disabled) return;
    if (room?.joined) {
      showRoom(roomId, room);
      return;
    }
    if (roomAction !== null) return;
    setRoomAction({ id: roomId, kind: 'join' });
    setError('');
    try {
      const joined = await studyApi.joinRoom(roomId);
      if (!mounted.current) return;
      updateRoom(joined);
      subscribeRoomRef.current(joined.id);
      showRoom(joined.id, joined);
    } catch (err) {
      if (mounted.current) setError((err as Error).message);
    } finally {
      if (mounted.current) setRoomAction(null);
    }
  }

  async function leaveRoom() {
    if (!activeRoom || activeRoom.roomKey === 'default' || roomAction !== null) return;
    const leaving = activeRoom;
    setRoomAction({ id: leaving.id, kind: 'leave' });
    setError('');
    try {
      const left = await studyApi.leaveRoom(leaving.id);
      if (!mounted.current) return;
      updateRoom(left);
      unsubscribeRoomRef.current(left.id);
      if (selectedRoomRef.current === left.id) {
        const fallback = fallbackRoom();
        if (fallback) showRoom(fallback.id, fallback);
      }
    } catch (err) {
      if (mounted.current) setError((err as Error).message);
    } finally {
      if (mounted.current) setRoomAction(null);
    }
  }

  function fallbackRoom(): StudyRoomSummary | undefined {
    return roomsRef.current.find(room => isDefaultRoom(room))
      ?? (defaultRoomRef.current
        ? { ...defaultRoomRef.current, joined: true, disabled: false, manageable: false }
        : undefined);
  }

  async function toggleRoomStatus(room: StudyRoomSummary) {
    if (!room.manageable || roomAction !== null) return;
    const kind = room.disabled ? 'enable' : 'disable';
    setRoomAction({ id: room.id, kind });
    setError('');
    try {
      const updated = room.disabled
        ? await studyApi.enableRoom(room.id)
        : await studyApi.disableRoom(room.id);
      if (!mounted.current) return;
      updateRoom(updated);
      if (updated.disabled) {
        unsubscribeRoomRef.current(updated.id);
        if (selectedRoomRef.current === updated.id) {
          const fallback = fallbackRoom();
          if (selectedConversationRef.current === null) {
            if (fallback) showRoom(fallback.id, fallback);
          } else {
            selectedRoomRef.current = fallback?.id ?? null;
          }
        }
      } else if (updated.joined) {
        subscribeRoomRef.current(updated.id);
      }
    } catch (err) {
      if (mounted.current) setError((err as Error).message);
    } finally {
      if (mounted.current) setRoomAction(null);
    }
  }

  async function deleteRoom(room: StudyRoomSummary) {
    if (!room.manageable || roomAction !== null) return;
    setRoomAction({ id: room.id, kind: 'delete' });
    setError('');
    const wasActive = selectedRoomRef.current === room.id && selectedConversationRef.current === null;
    try {
      await studyApi.deleteRoom(room.id);
      if (!mounted.current) return;
      unsubscribeRoomRef.current(room.id);
      replaceRooms(roomsRef.current.filter(item => item.id !== room.id));
      if (wasActive) {
        const fallback = fallbackRoom();
        if (fallback) showRoom(fallback.id, fallback);
      } else if (selectedRoomRef.current === room.id) {
        selectedRoomRef.current = fallbackRoom()?.id ?? null;
      }
    } catch (err) {
      if (mounted.current) setError((err as Error).message);
    } finally {
      if (mounted.current) setRoomAction(null);
    }
  }

  async function createRoom(event: FormEvent) {
    event.preventDefault();
    const name = newRoomName.trim();
    if (!name || creating) return;
    setCreating(true);
    setError('');
    try {
      const created = await studyApi.createRoom(name);
      if (!mounted.current) return;
      updateRoom(created);
      setNewRoomName('');
      setCreateOpen(false);
      subscribeRoomRef.current(created.id);
      showRoom(created.id, created);
    } catch (err) {
      if (mounted.current) setError((err as Error).message);
    } finally {
      if (mounted.current) setCreating(false);
    }
  }

  async function openPrivate(peerId: number) {
    if (opening !== null) return;
    setOpening(peerId);
    setError('');
    try {
      const value = await studyApi.open(peerId);
      if (!mounted.current) return;
      setConversations(values => [value, ...values.filter(item => item.id !== value.id)]);
      showConversation(value);
    } catch (err) {
      if (mounted.current) setError((err as Error).message);
    } finally {
      if (mounted.current) setOpening(null);
    }
  }

  async function send(event: FormEvent) {
    event.preventDefault();
    if (!draft.trim() || sending || !activeRoom) return;
    const value = draft;
    const key = channel;
    const conversation = selected;
    const roomId = activeRoom.id;
    const emojiOnly = /^[\p{Extended_Pictographic}\p{Emoji_Component}\s]+$/u.test(value.trim());
    setSending(true);
    setError('');
    try {
      const messageType = emojiOnly ? 'EMOJI' : 'TEXT';
      const message = conversation
        ? await studyApi.privateSend(conversation.id, value.trim(), messageType)
        : await studyApi.roomSend(roomApiId(roomId), value.trim(), messageType);
      put([message], key);
      setDrafts(values => values[key] === value ? { ...values, [key]: '' } : values);
      nearBottom.current = true;
      window.dispatchEvent(new Event('fanqie:activity'));
    } catch (err) {
      if (mounted.current) setError((err as Error).message);
    } finally {
      if (mounted.current) {
        setSending(false);
        input.current?.focus();
      }
    }
  }

  return <section className="study-room" aria-label="自习室">
    <aside className="study-sidebar">
      <div className="study-sidebar-title">
        <h2><Users size={18} />自习室</h2>
        <button className="icon-button" type="button" title="创建自习室" aria-label="创建自习室" onClick={() => setCreateOpen(value => !value)}>
          {createOpen ? <X size={17} /> : <Plus size={17} />}
        </button>
      </div>
      {createOpen && <form className="study-create-room" onSubmit={createRoom}>
        <label htmlFor="study-room-name">自习室名称</label>
        <input id="study-room-name" autoFocus maxLength={120} placeholder="例如：数学冲刺" value={newRoomName} onChange={event => setNewRoomName(event.target.value)} />
        <button className="command compact" disabled={creating || !newRoomName.trim()}>
          {creating ? <Loader2 size={15} className="spin" /> : <Plus size={15} />}创建
        </button>
      </form>}

      <h3>房间 <span>{rooms.length}</span></h3>
      <div className="study-room-list">
        {rooms.length === 0 && <p className="study-muted">正在加载自习室...</p>}
        {rooms.map(room => {
          const busy = roomAction?.id === room.id;
          const label = room.disabled ? `${room.name}（已禁用）` : room.joined ? `进入${room.name}` : `加入${room.name}`;
          return <div key={room.id} className={`study-room-entry ${room.disabled ? 'disabled' : ''}`}>
            <button
              className={`study-channel study-room-channel ${!selected && selectedRoomId === room.id ? 'selected' : ''}`}
              type="button"
              aria-label={label}
              disabled={busy || room.disabled}
              onClick={() => void joinRoom(room.id)}
            >
              {busy && roomAction?.kind !== 'disable' && roomAction?.kind !== 'enable' ? <Loader2 size={17} className="spin" /> : <MessageCircle size={17} />}
              <span className="study-room-name"><strong>{room.name}</strong><small><Users size={12} />{room.memberCount} 人{room.disabled && <em>已禁用</em>}</small></span>
              {!room.joined && !room.disabled && <span className="study-room-action">加入</span>}
              {unread[roomMessageKey(room.id)] > 0 && <b>{unread[roomMessageKey(room.id)]}</b>}
            </button>
            {room.manageable && !isDefaultRoom(room) && <div className="study-room-management" aria-label={`${room.name}管理`}>
              <button
                className="icon-button study-room-manage"
                type="button"
                title={room.disabled ? '启用自习室' : '禁用自习室'}
                aria-label={room.disabled ? '启用自习室' : '禁用自习室'}
                disabled={busy}
                onClick={() => void toggleRoomStatus(room)}
              >
                {busy && (roomAction?.kind === 'disable' || roomAction?.kind === 'enable') ? <Loader2 size={15} className="spin" /> : <Power size={15} />}
              </button>
              <button
                className="icon-button study-room-manage danger"
                type="button"
                title={`删除${room.name}`}
                aria-label={`删除${room.name}`}
                disabled={busy}
                onClick={() => void deleteRoom(room)}
              >
                {busy && roomAction?.kind === 'delete' ? <Loader2 size={15} className="spin" /> : <Trash2 size={15} />}
              </button>
            </div>}
          </div>;
        })}
      </div>

      <AmbientSound />

      <h3>当前在线 <span>{online.length}</span></h3>
      <div className="study-people">
        {online.length === 0 && <p className="study-muted">暂时没有在线同学</p>}
        {online.map(person => <button
          key={person.id}
          className="study-person"
          disabled={person.id === user.id || opening !== null}
          aria-label={person.id === user.id ? `${person.nickname}（我）` : `私聊 ${person.nickname}`}
          onClick={() => void openPrivate(person.id)}
        >
          <span className="study-avatar">{person.nickname.slice(0, 1)}</span>
          <span>{person.nickname}{person.id === user.id ? '（我）' : ''}</span>
          {opening === person.id && <Loader2 size={14} className="spin" />}
        </button>)}
      </div>

      <h3>私聊</h3>
      <div className="study-conversations">
        {conversations.length === 0 && <p className="study-muted">暂无私聊</p>}
        {conversations.map(chat => <button
          key={chat.id}
          className={`study-channel ${selected?.id === chat.id ? 'selected' : ''}`}
          onClick={() => showConversation(chat)}
        >
          <MessageCircle size={16} />
          <span>{chat.peerName}</span>
          {unread[privateMessageKey(chat.id)] > 0 && <b>{unread[privateMessageKey(chat.id)]}</b>}
        </button>)}
      </div>
    </aside>

    <section className="study-chat" aria-label={selected ? '私聊消息' : '公屏消息'}>
      <header className="study-chat-head">
        <div className="study-chat-title">
          <div>
            <h2>{selected?.peerName ?? activeRoom?.name ?? '自习室'}</h2>
            <span className="study-muted">{selected ? '私聊' : `公屏 · ${activeRoom?.memberCount ?? 0} 位成员`}</span>
          </div>
          {!selected && activeRoom && !isDefaultRoom(activeRoom) && <button
            className="icon-button"
            type="button"
            title="退出自习室"
            aria-label="退出自习室"
            disabled={roomAction?.id === activeRoom?.id}
            onClick={() => void leaveRoom()}
          >
            {roomAction?.id === activeRoom?.id ? <Loader2 size={16} className="spin" /> : <LogOut size={16} />}
          </button>}
        </div>
        <span className={`study-connection ${connected ? 'online' : ''}`}>
          {connected ? <Wifi size={15} /> : <WifiOff size={15} />}{connected ? '已连接' : '连接中'}
        </span>
      </header>

      <div
        className="study-messages"
        role="log"
        aria-live="polite"
        ref={list}
        onScroll={() => {
          const element = list.current;
          if (element) {
            nearBottom.current = element.scrollHeight - element.scrollTop - element.clientHeight < 80;
            if (nearBottom.current) setNewBelow(false);
          }
        }}
      >
        {loading && <p className="study-muted" role="status">正在加载消息...</p>}
        {!loading && visibleMessages.length === 0 && <div className="study-empty"><MessageCircle size={32} /><p>还没有消息</p></div>}
        {visibleMessages.map(message => <article key={message.id} className={`study-message ${message.senderId === user.id ? 'mine' : ''}`}>
          <div className="study-message-meta">
            <strong>{message.senderName}</strong>
            <time dateTime={message.createdAt}>{new Date(message.createdAt).toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })}</time>
          </div>
          <p className={message.messageType === 'EMOJI' ? 'study-emoji-message' : ''}>{message.content}</p>
        </article>)}
      </div>

      {newBelow && <button className="study-new" onClick={() => {
        nearBottom.current = true;
        if (list.current) list.current.scrollTop = list.current.scrollHeight;
        setNewBelow(false);
      }}><ArrowDown size={16} />新消息</button>}

      {error && <div role="alert" className="study-error">
        {error}
        <button onClick={() => { setError(''); reloadSelected(); }}>重试加载</button>
      </div>}

      <form className="study-composer" onSubmit={send}>
        <textarea
          ref={input}
          aria-label="消息"
          placeholder={selected ? `发消息给 ${selected.peerName}` : `发到${activeRoom?.name ?? '公屏'}`}
          rows={2}
          maxLength={500}
          value={draft}
          onChange={event => setDrafts(values => ({ ...values, [channel]: event.target.value }))}
          onKeyDown={event => {
            if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) {
              event.preventDefault();
              event.currentTarget.form?.requestSubmit();
            }
          }}
        />
        <div className="study-composer-actions">
          <div className="study-emoji-picker">
            <button className="icon-button" type="button" title="表情" aria-expanded={picker} onClick={() => setPicker(!picker)}><Smile size={20} /></button>
            {picker && <div className="study-emojis" role="group" aria-label="选择表情">
              {emojis.map(([emoji, name]) => <button
                type="button"
                key={name}
                title={name}
                aria-label={name}
                onClick={() => {
                  setDrafts(values => ({ ...values, [channel]: ((values[channel] ?? '') + emoji).slice(0, 500) }));
                  setPicker(false);
                  input.current?.focus();
                }}
              >{emoji}</button>)}
            </div>}
          </div>
          <small>{draft.length}/500</small>
          <button className="command" aria-label="发送消息" disabled={sending || !draft.trim() || !activeRoom}>
            <Send size={17} />{sending ? '发送中' : '发送'}
          </button>
        </div>
      </form>
    </section>
  </section>;
}
