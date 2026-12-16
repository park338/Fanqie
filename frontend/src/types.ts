export type TimerMode = 'POMODORO' | 'SHORT_BREAK' | 'LONG_BREAK';
export type TimerRunStatus = 'NEW' | 'PLAYING' | 'PAUSED';
export type ScheduleStatus = 'PLANNED' | 'IN_PROGRESS' | 'DONE' | 'SKIPPED';
export type ScheduleSource = 'USER' | 'AGENT';

export interface Settings {
  workMinutes: number;
  shortBreakMinutes: number;
  longBreakMinutes: number;
  longBreakInterval: number;
  notificationsEnabled: boolean;
  alarmSound: string;
  alarmRepeat: boolean;
  alarmVolume: number;
  theme: string;
  overtimeEnabled: boolean;
  autoStartNext: boolean;
}

export interface Task {
  id: number;
  title: string;
  estimatedPomodoros: number;
  completedPomodoros: number;
  done: boolean;
  active: boolean;
  sortOrder: number;
  course: string | null;
  taskType: string | null;
  priority: number;
  dueDate: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface TimerState {
  mode: TimerMode;
  status: TimerRunStatus;
  totalSeconds: number;
  remainingSeconds: number;
  overtimeSeconds?: number;
  sessionId: number | null;
  activeTaskId: number | null;
  activeTaskTitle: string | null;
  completedPomodorosToday: number;
  hint: string;
}

export interface ScheduleItem {
  id: number;
  title: string;
  startAt: string;
  endAt: string;
  status: ScheduleStatus;
  source: ScheduleSource;
  taskId: number | null;
  taskTitle: string | null;
  notes: string | null;
}

export interface AuthUser {
  id: number;
  username: string;
  nickname: string;
}

export type ScheduleInput = Omit<ScheduleItem, 'id' | 'taskTitle'>;

export interface Stats {
  completedPomodorosToday: number;
  sessionsToday: number;
  interruptionsToday: number;
  unfinishedTasks: number;
  recentSessions: Array<{
    id: number;
    mode: TimerMode;
    status: string;
    taskTitle: string | null;
    startedAt: string;
    endedAt: string | null;
    elapsedSeconds: number;
  }>;
}

export interface DailyStats {
  date: string;
  completedPomodoros: number;
  sessions: number;
  interruptions: number;
  focusMinutes: number;
}

export interface StatsTrend {
  days: DailyStats[];
}

export type ReportRange = 'WEEK' | 'MONTH' | 'LAST30';

export interface HourlyFocus {
  hour: number;
  focusMinutes: number;
}

export interface TaskEstimate {
  id: number;
  title: string;
  estimatedPomodoros: number;
  completedPomodoros: number;
  done: boolean;
  deviationPercent: number;
}

export interface StatsReport {
  range: ReportRange;
  from: string;
  to: string;
  completedPomodoros: number;
  focusMinutes: number;
  sessions: number;
  interruptions: number;
  activeDays: number;
  bestHour: number;
  bestHourMinutes: number;
  tasksDone: number;
  tasksTotal: number;
  days: DailyStats[];
  hours: HourlyFocus[];
  tasks: TaskEstimate[];
}

export interface Achievement {
  code: string;
  title: string;
  description: string;
  category: 'focus' | 'streak' | 'habit' | 'ai' | 'social';
  unlocked: boolean;
  unlockedAt: string | null;
  progress: number;
  target: number;
}

export interface Achievements {
  streakDays: number;
  longestStreakDays: number;
  totalPomodoros: number;
  items: Achievement[];
}

export interface Interruption {
  id: number;
  note: string;
  taskId: number | null;
  taskTitle: string | null;
  timerSessionId: number | null;
  occurredAt: string;
}

export interface ScheduleBlock {
  title: string;
  startAt: string;
  endAt: string;
  notes: string | null;
  taskId: number | null;
}

export interface AgentAdvice {
  conversationId: number;
  advice: string;
  reasoningSummary: string;
  warnings: string[];
}

export interface AgentPlan {
  draftId: number;
  title: string;
  advice: string;
  reasoningSummary: string;
  blocks: ScheduleBlock[];
  warnings: string[];
}

export interface ScheduleBlockPreview {
  index: number;
  block: ScheduleBlock;
  conflict: boolean;
  conflictMessage: string | null;
}

export interface AgentPlanPreview {
  draftId: number;
  blocks: ScheduleBlockPreview[];
}
