import type {
  AgentAdvice,
  AgentPlan,
  AgentPlanPreview,
  Achievements,
  Interruption,
  ReportRange,
  ScheduleItem,
  ScheduleInput,
  Settings,
  Stats,
  StatsReport,
  StatsTrend,
  Task,
  TimerMode,
  TimerState,
  AuthUser
} from './types';
import type { TimeMasterInput, TimeMasterPlan } from './timeMaster';
import { currentTabId } from './tabSession';

export class ApiError extends Error {
  constructor(message: string, public status: number) { super(message); }
}

export async function request<T>(url: string, init?: RequestInit): Promise<T> {
  const headers = new Headers(init?.headers);
  if (!headers.has('Content-Type')) headers.set('Content-Type', 'application/json');
  headers.set('X-Fanqie-Tab', await currentTabId());
  const send = () => fetch(url, {
    ...init,
    credentials: 'include',
    headers
  });
  // Serialize cookie creation/rotation across tabs, including simultaneous first logins.
  const response = navigator.locks && (url === '/api/auth/login' || url === '/api/auth/register')
    ? await navigator.locks.request('fanqie-login', send) : await send();
  if (!response.ok) {
    if (response.status === 401 && !url.startsWith('/api/auth/')) {
      window.dispatchEvent(new Event('fanqie:unauthorized'));
    }
    let message = `请求失败 (${response.status})`;
    try {
      const body = await response.json();
      message = body.message ?? message;
    } catch {
      // Keep the generic message.
    }
    throw new ApiError(message, response.status);
  }
  if (response.status === 204) {
    return undefined as T;
  }
  return response.json() as Promise<T>;
}

async function downloadCsv(range: ReportRange): Promise<void> {
  const headers = new Headers();
  headers.set('X-Fanqie-Tab', await currentTabId());
  const response = await fetch(`/api/stats/report.csv?range=${range}`, {
    credentials: 'include',
    headers
  });
  if (!response.ok) {
    throw new ApiError(`导出失败 (${response.status})`, response.status);
  }
  const blob = await response.blob();
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = `fanqie-report-${range.toLowerCase()}.csv`;
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  URL.revokeObjectURL(url);
}

export const api = {
  me: () => request<AuthUser>('/api/auth/me'),
  login: (input: { username: string; password: string }) => request<AuthUser>('/api/auth/login', { method: 'POST', body: JSON.stringify(input) }),
  register: (input: { username: string; password: string; nickname: string }) => request<AuthUser>('/api/auth/register', { method: 'POST', body: JSON.stringify(input) }),
  logout: () => request<void>('/api/auth/logout', { method: 'POST' }),
  updateProfile: (nickname: string) => request<AuthUser>('/api/auth/profile', { method: 'PATCH', body: JSON.stringify({ nickname }) }),
  updatePassword: (currentPassword: string, newPassword: string) => request<void>('/api/auth/password', { method: 'PATCH', body: JSON.stringify({ currentPassword, newPassword }) }),
  settings: () => request<Settings>('/api/settings'),
  updateSettings: (settings: Settings) =>
    request<Settings>('/api/settings', { method: 'PUT', body: JSON.stringify(settings) }),

  tasks: () => request<Task[]>('/api/tasks'),
  createTask: (task: Omit<Task, 'id' | 'completedPomodoros' | 'done' | 'active' | 'sortOrder' | 'createdAt' | 'updatedAt'>) =>
    request<Task>('/api/tasks', { method: 'POST', body: JSON.stringify(task) }),
  updateTask: (id: number, patch: Partial<Task>) =>
    request<Task>(`/api/tasks/${id}`, { method: 'PATCH', body: JSON.stringify(patch) }),
  deleteTask: (id: number) => request<void>(`/api/tasks/${id}`, { method: 'DELETE' }),
  reorderTasks: (taskIds: number[]) =>
    request<Task[]>('/api/tasks/reorder', { method: 'POST', body: JSON.stringify({ taskIds }) }),
  setActiveTask: (id: number) => request<Task>(`/api/tasks/${id}/active`, { method: 'POST' }),

  timer: () => request<TimerState>('/api/timer'),
  startTimer: (mode?: TimerMode) =>
    request<TimerState>('/api/timer/start', { method: 'POST', body: JSON.stringify({ mode }) }),
  startTimerForTask: (taskId: number) =>
    request<TimerState>(`/api/timer/start/task/${taskId}`, { method: 'POST' }),
  pauseTimer: () => request<TimerState>('/api/timer/pause', { method: 'POST' }),
  resetTimer: () => request<TimerState>('/api/timer/reset', { method: 'POST' }),
  skipTimer: () => request<TimerState>('/api/timer/skip', { method: 'POST' }),
  completeTimer: () => request<TimerState>('/api/timer/complete', { method: 'POST' }),

  scheduleToday: () => request<ScheduleItem[]>('/api/schedule/today'),
  scheduleUpcoming: (days = 14) => request<ScheduleItem[]>(`/api/schedule/upcoming?days=${days}`),
  createSchedule: (item: ScheduleInput) =>
    request<ScheduleItem>('/api/schedule', { method: 'POST', body: JSON.stringify(item) }),
  updateSchedule: (id: number, item: ScheduleInput) =>
    request<ScheduleItem>(`/api/schedule/today/${id}`, { method: 'PATCH', body: JSON.stringify(item) }),
  deleteSchedule: (id: number) => request<void>(`/api/schedule/today/${id}`, { method: 'DELETE' }),

  stats: () => request<Stats>('/api/stats/today'),
  statsTrend: (days = 7) => request<StatsTrend>(`/api/stats/range?days=${days}`),
  statsReport: (range: ReportRange) => request<StatsReport>(`/api/stats/report?range=${range}`),
  achievements: () => request<Achievements>('/api/achievements'),
  downloadReportCsv: (range: ReportRange) => downloadCsv(range),
  interruptionsToday: () => request<Interruption[]>('/api/interruptions/today'),
  recordInterruption: (note: string) =>
    request<Interruption>('/api/interruptions', { method: 'POST', body: JSON.stringify({ note }) }),
  advice: (question: string) =>
    request<AgentAdvice>('/api/agent/advice', { method: 'POST', body: JSON.stringify({ question }) }),
  plan: (question: string) =>
    request<AgentPlan>('/api/agent/plan', { method: 'POST', body: JSON.stringify({ question }) }),
  timeMasterPlan: (input: TimeMasterInput) =>
    request<TimeMasterPlan>('/api/agent/time-master', { method: 'POST', body: JSON.stringify(input) }),
  previewPlan: (draftId: number) => request<AgentPlanPreview>(`/api/agent/plan/${draftId}/preview`),
  rejectPlan: (draftId: number) => request(`/api/agent/plan/${draftId}/reject`, { method: 'POST' }),
  applyPlan: (draftId: number, blockIndexes?: number[]) =>
    request<ScheduleItem[]>(`/api/agent/plan/${draftId}/apply`, {
      method: 'POST',
      body: JSON.stringify({ blockIndexes })
    })
};
