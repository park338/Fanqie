import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import ReviewPage from '../src/ReviewPage';

const report = {
  range: 'WEEK',
  from: '2026-12-14',
  to: '2026-12-20',
  completedPomodoros: 8,
  focusMinutes: 214,
  sessions: 8,
  interruptions: 1,
  activeDays: 2,
  bestHour: 9,
  bestHourMinutes: 53,
  tasksDone: 2,
  tasksTotal: 4,
  days: Array.from({ length: 7 }, (_, index) => ({
    date: `2026-12-${String(14 + index).padStart(2, '0')}`,
    completedPomodoros: index === 0 ? 8 : 0,
    sessions: index === 0 ? 8 : 0,
    interruptions: 0,
    focusMinutes: index === 0 ? 214 : 0
  })),
  hours: Array.from({ length: 24 }, (_, hour) => ({
    hour,
    focusMinutes: hour === 9 ? 53 : hour === 6 ? 25 : 0
  })),
  tasks: [
    { id: 1, title: '前端页面重构', estimatedPomodoros: 4, completedPomodoros: 6, done: false, deviationPercent: 50 },
    { id: 2, title: '课程笔记整理', estimatedPomodoros: 5, completedPomodoros: 2, done: true, deviationPercent: -60 }
  ]
};

const achievements = {
  streakDays: 3,
  longestStreakDays: 7,
  totalPomodoros: 12,
  items: [
    { code: 'FIRST_POMODORO', title: '第一颗番茄', description: '完成第 1 个番茄', category: 'focus', unlocked: true, unlockedAt: '2026-12-14T10:00:00', progress: 1, target: 1 },
    { code: 'STREAK_3', title: '三日连胜', description: '连续 3 天完成番茄', category: 'streak', unlocked: false, unlockedAt: null, progress: 2, target: 3 }
  ]
};

function json(value: unknown) {
  return Promise.resolve(new Response(JSON.stringify(value), { status: 200, headers: { 'Content-Type': 'application/json' } }));
}

describe('ReviewPage', () => {
  beforeEach(() => {
    sessionStorage.clear();
    vi.stubGlobal('fetch', vi.fn((input: RequestInfo | URL) => {
      const url = input.toString();
      if (url.startsWith('/api/stats/report?range=WEEK')) return json(report);
      if (url.startsWith('/api/stats/report?range=MONTH')) return json({ ...report, range: 'MONTH', completedPomodoros: 9, from: '2026-12-01', to: '2026-12-31' });
      if (url === '/api/achievements') return json(achievements);
      return Promise.resolve(new Response('{}', { status: 404 }));
    }));
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('renders the weekly report, task calibration and badges', async () => {
    render(<ReviewPage />);

    expect(await screen.findByText('看看最近，再稳稳向前')).toBeInTheDocument();
    expect(await screen.findByText('超出预估 50%')).toBeInTheDocument();
    expect(screen.getByText('比预估省 60%')).toBeInTheDocument();
    expect(await screen.findByText('第一颗番茄')).toBeInTheDocument();
    expect(screen.getByText('三日连胜')).toBeInTheDocument();
    expect(screen.getByText('2/3')).toBeInTheDocument();
    expect(screen.getByText('连续 3 天')).toBeInTheDocument();
  });

  it('switches between week and month reports', async () => {
    const user = userEvent.setup();
    render(<ReviewPage />);

    await screen.findByText('超出预估 50%');
    await user.click(screen.getByRole('tab', { name: '本月' }));

    await waitFor(() => {
      expect(fetch).toHaveBeenCalledWith('/api/stats/report?range=MONTH', expect.anything());
    });
    expect(await screen.findByText('9')).toBeInTheDocument();
  });
});
