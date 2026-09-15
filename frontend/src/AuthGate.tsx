import { FormEvent, ReactNode, useEffect, useState } from 'react';
import { Loader2, LogIn, LogOut, Save, UserRound, X } from 'lucide-react';
import { api, ApiError } from './api';
import type { AuthUser } from './types';
import './auth.css';

export interface AccountProps {
  user: AuthUser;
  onUser: (user: AuthUser) => void;
  onLogout: () => Promise<void>;
}

export default function AuthGate({ children }: { children: (account: AccountProps) => ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [checking, setChecking] = useState(true);
  const [connectionError, setConnectionError] = useState('');
  const [error, setError] = useState('');
  const [register, setRegister] = useState(false);
  const [busy, setBusy] = useState(false);
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [nickname, setNickname] = useState('');

  useEffect(() => {
    let active = true;
    const expired = () => { setUser(null); setError('登录已过期，请重新登录'); };
    window.addEventListener('fanqie:unauthorized', expired);
    api.me().then(value => { if (active) setUser(value); }).catch(err => {
      if (active && !(err instanceof ApiError && err.status === 401)) setConnectionError(err.message);
    }).finally(() => { if (active) setChecking(false); });
    return () => { active = false; window.removeEventListener('fanqie:unauthorized', expired); };
  }, []);

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (busy) return;
    setBusy(true); setError('');
    try {
      const value = register ? await api.register({ username: username.trim(), password, nickname: nickname.trim() })
        : await api.login({ username: username.trim(), password });
      setPassword(''); setUser(value);
    } catch (err) { setError((err as Error).message); }
    finally { setBusy(false); }
  }

  async function logout() {
    await api.logout();
    setUser(null); setPassword(''); setError('');
  }

  if (checking) return <main className="auth-screen" aria-busy="true"><Loader2 className="spin" aria-label="正在检查登录" /></main>;
  if (user) return children({ user, onUser: setUser, onLogout: logout });
  return <main className="auth-screen">
    <section className="auth-content" aria-label="Fanqie 账户">
      <div className="brand"><span className="tomato-mark" aria-hidden="true" /><h1>Fanqie</h1></div>
      <h2>{register ? '创建账户' : '欢迎回来'}</h2>
      {connectionError ? <div role="alert"><p>{connectionError}</p><button className="command" onClick={() => window.location.reload()}>重试连接</button></div>
        : <form onSubmit={submit} className="account-form">
          <label>用户名<input autoFocus autoComplete="username" minLength={3} maxLength={64} required value={username} onChange={event => setUsername(event.target.value)} /></label>
          {register && <label>昵称<input autoComplete="nickname" maxLength={64} required value={nickname} onChange={event => setNickname(event.target.value)} /></label>}
          <label>密码<input type="password" autoComplete={register ? 'new-password' : 'current-password'} minLength={8} maxLength={72} required value={password} onChange={event => setPassword(event.target.value)} /></label>
          {error && <p role="alert" className="account-error">{error}</p>}
          <button className="command account-submit" disabled={busy} type="submit">{busy ? <Loader2 size={18} className="spin" /> : <LogIn size={18} />}{register ? '注册并登录' : '登录'}</button>
          <button className="account-switch" type="button" disabled={busy} onClick={() => { setRegister(!register); setError(''); }}>{register ? '已有账户，去登录' : '创建新账户'}</button>
        </form>}
    </section>
  </main>;
}

export function AccountMenu({ user, onUser, onLogout }: AccountProps) {
  const [open, setOpen] = useState(false);
  const [nickname, setNickname] = useState(user.nickname);
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [notice, setNotice] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  async function run(action: () => Promise<void>) {
    setBusy(true); setError(''); setNotice('');
    try { await action(); } catch (err) { setError((err as Error).message); }
    finally { setBusy(false); }
  }
  return <>
    <button className="icon-button" title={`账户：${user.nickname}`} aria-label="账户设置" onClick={() => setOpen(true)}><UserRound size={18} /></button>
    {open && <aside className="settings-drawer account-drawer" role="dialog" aria-modal="true" aria-label="账户设置" onKeyDown={event => { if (event.key === 'Escape') setOpen(false); }}>
      <section className="settings-sheet">
        <div className="sheet-head"><h2>账户设置</h2><button type="button" title="关闭账户设置" onClick={() => setOpen(false)}><X size={18} /></button></div>
        <p className="account-username">{user.username}</p>
        <form className="account-form" onSubmit={event => { event.preventDefault(); void run(async () => { onUser(await api.updateProfile(nickname)); setNotice('昵称已保存'); }); }}>
          <label>昵称<input autoFocus maxLength={64} required value={nickname} onChange={event => setNickname(event.target.value)} /></label>
          <button className="command" disabled={busy}><Save size={16} />保存昵称</button>
        </form>
        <form className="account-form password-form" onSubmit={event => { event.preventDefault(); void run(async () => { await api.updatePassword(currentPassword, newPassword); setCurrentPassword(''); setNewPassword(''); setNotice('密码已修改'); }); }}>
          <label>当前密码<input type="password" required autoComplete="current-password" value={currentPassword} onChange={event => setCurrentPassword(event.target.value)} /></label>
          <label>新密码<input type="password" minLength={8} maxLength={72} required autoComplete="new-password" value={newPassword} onChange={event => setNewPassword(event.target.value)} /></label>
          <button className="command" disabled={busy}><Save size={16} />修改密码</button>
        </form>
        {notice && <p role="status">{notice}</p>}{error && <p className="account-error" role="alert">{error}</p>}
        <button className="command account-logout" disabled={busy} onClick={() => void run(onLogout)}><LogOut size={16} />退出登录</button>
      </section>
    </aside>}
  </>;
}
