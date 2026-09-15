import { FormEvent, useEffect, useRef, useState } from 'react';
import { Client } from '@stomp/stompjs';
import { ArrowDown, Loader2, MessageCircle, Send, Smile, Users, Wifi, WifiOff } from 'lucide-react';
import { api, ApiError } from './api';
import { studyApi } from './studyApi';
import { currentTabId } from './tabSession';
import type { Conversation, StudyMessage, StudyUser } from './studyApi';
import type { AuthUser } from './types';
import './study.css';

const emojis = [['👍', '赞'], ['💪', '加油'], ['😊', '微笑'], ['🎉', '庆祝'], ['🍅', '番茄'], ['📚', '学习'], ['☕', '休息'], ['❤️', '爱心']];
const keyOf = (id: number | null) => id === null ? 'room' : String(id);
const merge = (left: StudyMessage[], right: StudyMessage[]) => [...new Map([...left, ...right].map(message => [message.id, message])).values()].sort((a, b) => a.id - b.id);

export default function StudyRoom({ user }: { user: AuthUser }) {
  const [room, setRoom] = useState<{ id: number; name: string } | null>(null);
  const [online, setOnline] = useState<StudyUser[]>([]);
  const [conversations, setConversations] = useState<Conversation[]>([]);
  const [selected, setSelected] = useState<Conversation | null>(null);
  const selectedRef = useRef<Conversation | null>(null);
  const [messages, setMessages] = useState<Record<string, StudyMessage[]>>({});
  const [drafts, setDrafts] = useState<Record<string, string>>({});
  const [unread, setUnread] = useState<Record<string, number>>({});
  const [connected, setConnected] = useState(false);
  const [loading, setLoading] = useState(true);
  const [sending, setSending] = useState(false);
  const [opening, setOpening] = useState<number | null>(null);
  const [error, setError] = useState('');
  const [picker, setPicker] = useState(false);
  const [newBelow, setNewBelow] = useState(false);
  const list = useRef<HTMLDivElement>(null);
  const input = useRef<HTMLTextAreaElement>(null);
  const mounted = useRef(true);
  const nearBottom = useRef(true);
  const channel = keyOf(selected?.id ?? null);
  const draft = drafts[channel] ?? '';
  const visibleMessages = messages[channel] ?? [];

  function put(incoming: StudyMessage[], id: number | null) {
    if (!mounted.current) return;
    const key = keyOf(id);
    setMessages(values => ({ ...values, [key]: merge(values[key] ?? [], incoming) }));
  }

  async function history(id: number | null) {
    put(await studyApi.history(id), id);
  }

  useEffect(() => {
    mounted.current = true;
    let live = true;
    const fail = (err: Error) => { if (live) setError(err.message); };
    const refreshPeople = async () => {
      const [people, chats] = await Promise.all([studyApi.online(), studyApi.conversations()]);
      if (live) { setOnline(people); setConversations(chats); }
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
        const receive = (value: StudyMessage) => {
          if (!live) return;
          put([value], value.conversationId);
          if (value.senderId !== user.id && keyOf(value.conversationId) !== keyOf(selectedRef.current?.id ?? null)) {
            const key = keyOf(value.conversationId);
            setUnread(counts => ({ ...counts, [key]: (counts[key] ?? 0) + 1 }));
          }
          if (value.conversationId !== null) void refreshPeople().catch(fail);
        };
        client.subscribe('/topic/rooms/1/messages', frame => receive(JSON.parse(frame.body) as StudyMessage));
        client.subscribe('/user/queue/private-messages', frame => receive(JSON.parse(frame.body) as StudyMessage));
        void history(selectedRef.current?.id ?? null).catch(fail);
        void refreshPeople().catch(fail);
      },
      onWebSocketClose: () => {
        if (!live) return;
        setConnected(false);
        void api.me().catch(err => {
          if (live && err instanceof ApiError && err.status === 401) window.dispatchEvent(new Event('fanqie:unauthorized'));
        });
      },
      onStompError: () => { if (live) { setConnected(false); setError('实时连接中断，正在重连'); } }
    });
    void studyApi.room().then(async value => {
      if (!live) return;
      setRoom(value);
      await Promise.all([history(null), refreshPeople()]);
      if (live) client.activate();
    }).catch(fail).finally(() => { if (live) setLoading(false); });
    const interval = window.setInterval(() => {
      void refreshPeople().catch(fail);
      if (!client.connected) void history(selectedRef.current?.id ?? null).catch(fail);
    }, 10000);
    return () => { live = false; mounted.current = false; window.clearInterval(interval); void client.deactivate(); };
  }, [user.id]);

  useEffect(() => {
    if (nearBottom.current && list.current) {
      list.current.scrollTop = list.current.scrollHeight;
      setNewBelow(false);
    } else { setNewBelow(true); }
  }, [visibleMessages]);

  function choose(value: Conversation | null) {
    selectedRef.current = value;
    setSelected(value); setError(''); setPicker(false); nearBottom.current = true;
    setUnread(counts => ({ ...counts, [keyOf(value?.id ?? null)]: 0 }));
    setLoading(true);
    void history(value?.id ?? null).catch(err => { if (mounted.current) setError(err.message); })
      .finally(() => { if (mounted.current) setLoading(false); });
    input.current?.focus();
  }

  async function openPrivate(peerId: number) {
    if (opening !== null) return;
    setOpening(peerId); setError('');
    try {
      const value = await studyApi.open(peerId);
      if (!mounted.current) return;
      setConversations(values => [value, ...values.filter(item => item.id !== value.id)]);
      choose(value);
    } catch (err) { setError((err as Error).message); }
    finally { setOpening(null); }
  }

  async function send(event: FormEvent) {
    event.preventDefault();
    if (!draft.trim() || sending || !room) return;
    setSending(true); setError('');
    const target = selected?.id ?? null;
    const value = draft;
    const emojiOnly = /^[\p{Extended_Pictographic}\p{Emoji_Component}\s]+$/u.test(value.trim());
    try {
      const message = await studyApi.send(target, value.trim(), emojiOnly ? 'EMOJI' : 'TEXT');
      put([message], target);
      setDrafts(values => ({ ...values, [keyOf(target)]: values[keyOf(target)] === value ? '' : values[keyOf(target)] }));
      nearBottom.current = true;
    } catch (err) { if (mounted.current) setError((err as Error).message); }
    finally { if (mounted.current) { setSending(false); input.current?.focus(); } }
  }

  return <section className="study-room" aria-label="自习室">
    <aside className="study-sidebar">
      <h2><Users size={18} />自习室</h2>
      <button className={`study-channel ${!selected ? 'selected' : ''}`} onClick={() => choose(null)}><MessageCircle size={18} /><span>{room?.name ?? '公共自习室'}</span>{unread.room > 0 && <b>{unread.room}</b>}</button>
      <h3>在线同学 <span>{online.length}</span></h3>
      <div className="study-people">
        {online.length === 0 && <p className="study-muted">暂时没有在线同学</p>}
        {online.map(person => <button key={person.id} className="study-person" disabled={person.id === user.id || opening !== null} aria-label={person.id === user.id ? `${person.nickname}（我）` : `私聊 ${person.nickname}`} onClick={() => void openPrivate(person.id)}>
          <span className="study-avatar">{person.nickname.slice(0, 1)}</span><span>{person.nickname}{person.id === user.id ? '（我）' : ''}</span>{opening === person.id && <Loader2 size={14} className="spin" />}
        </button>)}
      </div>
      <h3>私聊</h3>
      <div className="study-conversations">
        {conversations.length === 0 && <p className="study-muted">暂无私聊</p>}
        {conversations.map(chat => <button key={chat.id} className={`study-channel ${selected?.id === chat.id ? 'selected' : ''}`} onClick={() => choose(chat)}><MessageCircle size={16} /><span>{chat.peerName}</span>{unread[String(chat.id)] > 0 && <b>{unread[String(chat.id)]}</b>}</button>)}
      </div>
    </aside>
    <section className="study-chat" aria-label={selected ? '私聊消息' : '公屏消息'}>
      <header className="study-chat-head"><div><h2>{selected?.peerName ?? room?.name ?? '公共自习室'}</h2><span className="study-muted">{selected ? '私聊' : '公屏'}</span></div><span className={`study-connection ${connected ? 'online' : ''}`}>{connected ? <Wifi size={15} /> : <WifiOff size={15} />}{connected ? '已连接' : '连接中'}</span></header>
      <div className="study-messages" role="log" aria-live="polite" ref={list} onScroll={() => { const el = list.current; if (el) { nearBottom.current = el.scrollHeight - el.scrollTop - el.clientHeight < 80; if (nearBottom.current) setNewBelow(false); } }}>
        {loading && <p className="study-muted" role="status">正在加载消息…</p>}
        {!loading && visibleMessages.length === 0 && <div className="study-empty"><MessageCircle size={32} /><p>还没有消息</p></div>}
        {visibleMessages.map(message => <article key={message.id} className={`study-message ${message.senderId === user.id ? 'mine' : ''}`}>
          <div className="study-message-meta"><strong>{message.senderName}</strong><time dateTime={message.createdAt}>{new Date(message.createdAt).toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })}</time></div>
          <p className={message.messageType === 'EMOJI' ? 'study-emoji-message' : ''}>{message.content}</p>
        </article>)}
      </div>
      {newBelow && <button className="study-new" onClick={() => { nearBottom.current = true; if (list.current) list.current.scrollTop = list.current.scrollHeight; setNewBelow(false); }}><ArrowDown size={16} />新消息</button>}
      {error && <div role="alert" className="study-error">{error}<button onClick={() => { setError(''); void history(selected?.id ?? null).catch(err => setError(err.message)); }}>重试加载</button></div>}
      <form className="study-composer" onSubmit={send}>
        <textarea ref={input} aria-label="消息" placeholder={selected ? `发消息给 ${selected.peerName}` : '发到公屏'} rows={2} maxLength={500} value={draft} onChange={event => setDrafts(values => ({ ...values, [channel]: event.target.value }))}
          onKeyDown={event => { if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) { event.preventDefault(); event.currentTarget.form?.requestSubmit(); } }} />
        <div className="study-composer-actions"><div className="study-emoji-picker">
          <button className="icon-button" type="button" title="表情" aria-expanded={picker} onClick={() => setPicker(!picker)}><Smile size={20} /></button>
          {picker && <div className="study-emojis" role="group" aria-label="选择表情">{emojis.map(([emoji, name]) => <button type="button" key={name} title={name} aria-label={name} onClick={() => { setDrafts(values => ({ ...values, [channel]: ((values[channel] ?? '') + emoji).slice(0, 500) })); setPicker(false); input.current?.focus(); }}>{emoji}</button>)}</div>}
        </div><small>{draft.length}/500</small><button className="command" aria-label="发送消息" disabled={sending || !draft.trim() || !room}><Send size={17} />{sending ? '发送中' : '发送'}</button></div>
      </form>
    </section>
  </section>;
}
