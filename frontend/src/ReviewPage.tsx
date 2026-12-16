import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { CalendarDays, Download, Loader2, Settings as SettingsIcon, Sparkles } from 'lucide-react';
import { api } from './api';
import { badgeEmojiFor } from './achievementMeta';
import type { Achievement, Achievements, ReportRange, StatsReport, TaskEstimate } from './types';
import './review.css';

const rangeOptions: Array<{ id: ReportRange; label: string }> = [
  { id: 'WEEK', label: '本周' },
  { id: 'MONTH', label: '本月' },
  { id: 'LAST30', label: '最近 30 天' }
];

function formatMinutes(minutes: number) {
  if (minutes < 60) return `${minutes} 分钟`;
  const hours = Math.floor(minutes / 60);
  const rest = minutes % 60;
  return rest === 0 ? `${hours} 小时` : `${hours} 小时 ${rest} 分钟`;
}

function shortDate(date: string) {
  return date.slice(5).replace('-', '/');
}

function hourLabel(hour: number) {
  return `${String(hour).padStart(2, '0')}:00`;
}

function biasLabel(task: TaskEstimate) {
  if (task.estimatedPomodoros <= 0) {
    return task.completedPomodoros > 0 ? `已投入 ${task.completedPomodoros} 个` : '未设预估';
  }
  if (task.completedPomodoros === 0) {
    return task.done ? '已完成' : '尚未开始';
  }
  if (task.completedPomodoros > task.estimatedPomodoros) {
    return `超出预估 ${task.deviationPercent}%`;
  }
  if (task.completedPomodoros === task.estimatedPomodoros) {
    return '符合预估';
  }
  if (task.done) {
    return `比预估省 ${Math.abs(task.deviationPercent)}%`;
  }
  return `进行中 ${task.completedPomodoros}/${task.estimatedPomodoros}`;
}

function biasClass(task: TaskEstimate) {
  if (task.estimatedPomodoros <= 0 || task.completedPomodoros === 0) return 'idle';
  if (task.completedPomodoros > task.estimatedPomodoros) return 'over';
  if (task.completedPomodoros === task.estimatedPomodoros) return 'ok';
  return task.done ? 'under' : 'progress';
}

function prefersReducedMotion() {
  return typeof window !== 'undefined' && typeof window.matchMedia === 'function'
    && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
}

/** Eases from the previous displayed value to the new target (cubic-out), so a range switch also re-animates. */
function useAnimatedNumber(target: number, duration = 800) {
  const [value, setValue] = useState(0);
  const currentRef = useRef(0);

  useEffect(() => {
    if (prefersReducedMotion()) {
      currentRef.current = target;
      setValue(target);
      return;
    }
    const from = currentRef.current;
    const delta = target - from;
    if (delta === 0) {
      setValue(target);
      return;
    }
    let frame = 0;
    const startedAt = performance.now();
    const tick = () => {
      const progress = Math.min(1, (performance.now() - startedAt) / duration);
      const eased = 1 - Math.pow(1 - progress, 3);
      const next = from + delta * eased;
      currentRef.current = next;
      setValue(next);
      if (progress < 1) {
        frame = window.requestAnimationFrame(tick);
      } else {
        currentRef.current = target;
        setValue(target);
      }
    };
    frame = window.requestAnimationFrame(tick);
    return () => window.cancelAnimationFrame(frame);
  }, [target, duration]);

  return value;
}

function AnimatedNumber({
  value,
  format = (n: number) => String(Math.round(n)),
  duration = 800
}: {
  value: number;
  format?: (n: number) => string;
  duration?: number;
}) {
  const animated = useAnimatedNumber(value, duration);
  return <>{format(animated)}</>;
}

export default function ReviewPage({
  onAchievements
}: {
  onAchievements?: (data: Achievements) => void;
} = {}) {
  const [range, setRange] = useState<ReportRange>('WEEK');
  const [report, setReport] = useState<StatsReport | null>(null);
  const [achievements, setAchievements] = useState<Achievements | null>(null);
  const [loading, setLoading] = useState(true);
  const [exporting, setExporting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const loadReport = useCallback(async (target: ReportRange) => {
    setLoading(true);
    setError(null);
    try {
      setReport(await api.statsReport(target));
    } catch (ex) {
      setError(ex instanceof Error ? ex.message : '加载复盘数据失败');
    } finally {
      setLoading(false);
    }
  }, []);

  const loadAchievements = useCallback(async () => {
    try {
      const data = await api.achievements();
      setAchievements(data);
      onAchievements?.(data);
    } catch {
      // The report stays useful even when the badge list fails.
    }
  }, [onAchievements]);

  useEffect(() => {
    void loadReport(range);
  }, [loadReport, range]);

  useEffect(() => {
    void loadAchievements();
  }, [loadAchievements]);

  async function handleExport() {
    if (exporting) return;
    setExporting(true);
    setError(null);
    try {
      await api.downloadReportCsv(range);
    } catch (ex) {
      setError(ex instanceof Error ? ex.message : '导出失败');
    } finally {
      setExporting(false);
    }
  }

  const maxPomodoro = useMemo(
    () => Math.max(1, ...(report?.days ?? []).map((day) => day.completedPomodoros)),
    [report]
  );
  const maxHour = useMemo(
    () => Math.max(1, ...(report?.hours ?? []).map((hour) => hour.focusMinutes)),
    [report]
  );
  const days = report?.days ?? [];
  const labelStep = Math.max(1, Math.ceil(days.length / 8));
  const topTasks = (report?.tasks ?? []).slice(0, 8);
  const rangeKey = report?.range ?? 'NONE';

  return (
    <section className="review-page" aria-label="复盘">
      <header className="review-hero">
        <div className="review-hero-copy">
          <span className="review-eyebrow">REVIEW · 复盘</span>
          <h2>看看最近，再稳稳向前</h2>
          <p>把每一颗番茄变成可调整的计划：哪里高效、哪里被打断、哪些任务该重新估时。</p>
        </div>
        <div className="review-hero-side">
          <div className="review-range" role="tablist" aria-label="统计范围">
            {rangeOptions.map((option) => (
              <button
                key={option.id}
                type="button"
                role="tab"
                aria-selected={range === option.id}
                className={range === option.id ? 'active' : ''}
                onClick={() => setRange(option.id)}
              >
                {option.label}
              </button>
            ))}
          </div>
          <button
            type="button"
            className="command primary review-export"
            disabled={exporting || !report}
            onClick={() => void handleExport()}
          >
            {exporting ? <Loader2 className="review-spin" size={16} /> : <Download size={16} />}
            <span>导出 CSV</span>
          </button>
        </div>
      </header>

      {error && (
        <div className="review-error" role="alert">
          {error}
        </div>
      )}

      <div className="review-kpis" aria-label="核心指标">
        <article className="review-kpi">
          <span>完成番茄</span>
          <strong>
            {report ? (
              <AnimatedNumber value={report.completedPomodoros} />
            ) : '—'}
          </strong>
          <small>{report ? `${report.sessions} 段计时` : '加载中'}</small>
        </article>
        <article className="review-kpi">
          <span>专注时长</span>
          <strong>
            {report ? (
              <AnimatedNumber value={report.focusMinutes} format={(n) => formatMinutes(Math.round(n))} />
            ) : '—'}
          </strong>
          <small>{report && report.activeDays > 0 ? `平均每天 ${Math.round(report.focusMinutes / report.activeDays)} 分钟` : '把西红柿煮熟'}</small>
        </article>
        <article className="review-kpi">
          <span>活跃天数</span>
          <strong>
            {report ? (
              <AnimatedNumber
                value={report.activeDays}
                format={(n) => `${Math.round(n)}/${report.days.length}`}
              />
            ) : '—'}
          </strong>
          <small>{report ? '有专注记录的天数' : '加载中'}</small>
        </article>
        <article className="review-kpi">
          <span>打断次数</span>
          <strong>
            {report ? <AnimatedNumber value={report.interruptions} /> : '—'}
          </strong>
          <small>{report && report.interruptions === 0 ? '节奏很稳' : '记下原因，下次避开'}</small>
        </article>
      </div>

      <div className="review-charts">
        <section className="panel review-chart-card">
          <div className="review-card-head">
            <div className="review-card-title">
              <CalendarDays size={18} />
              <h3>每日番茄</h3>
            </div>
            <span>{report ? `${report.from} → ${report.to}` : ''}</span>
          </div>
          {loading && !report ? (
            <div className="review-loading"><Loader2 className="review-spin" size={18} /> 正在整理复盘数据…</div>
          ) : (
            <div className="review-bars" role="img" aria-label="每日完成番茄柱状图">
              {days.map((day, index) => {
                const pct = Math.round((day.completedPomodoros / maxPomodoro) * 100);
                const showLabel = index === 0 || index === days.length - 1 || index % labelStep === 0;
                return (
                  <div
                    className="review-bar-col"
                    key={`${rangeKey}-${day.date}`}
                    title={`${day.date} · ${day.completedPomodoros} 个番茄 · ${day.focusMinutes} 分钟`}
                  >
                    <span className="review-bar-value">
                      {day.completedPomodoros > 0 ? (
                        <AnimatedNumber value={day.completedPomodoros} duration={700} />
                      ) : ''}
                    </span>
                    <div className="review-bar-track">
                      {day.completedPomodoros > 0 && (
                        <div
                          className="review-bar-fill"
                          style={{
                            ['--h' as string]: `${pct}%`,
                            animationDelay: `${Math.min(index, 24) * 25}ms`
                          }}
                        />
                      )}
                    </div>
                    <span className="review-bar-label">{showLabel ? shortDate(day.date) : ''}</span>
                  </div>
                );
              })}
            </div>
          )}
        </section>

        <section className="panel review-chart-card">
          <div className="review-card-head">
            <div className="review-card-title">
              <Sparkles size={18} />
              <h3>高效时段</h3>
            </div>
            <span>按开始时间统计</span>
          </div>
          <p className="review-best-hour">
            {report && report.bestHour >= 0 ? (
              <>
                最高效在 <strong>{hourLabel(report.bestHour)}–{hourLabel((report.bestHour + 1) % 24)}</strong>，累计{' '}
                <AnimatedNumber value={report.bestHourMinutes} format={(n) => `${Math.round(n)} 分钟`} duration={700} />
              </>
            ) : (
              '还没有足够的专注记录'
            )}
          </p>
          <div className="review-hours" role="img" aria-label="24 小时专注分布">
            {(report?.hours ?? []).map((entry, index) => {
              const pct = Math.round((entry.focusMinutes / maxHour) * 100);
              return (
                <div
                  className="review-hour-col"
                  key={`${rangeKey}-${entry.hour}`}
                  title={`${hourLabel(entry.hour)} · ${entry.focusMinutes} 分钟`}
                >
                  <div className="review-hour-track">
                    {entry.focusMinutes > 0 && (
                      <div
                        className={`review-hour-fill ${entry.hour === report?.bestHour ? 'best' : ''}`}
                        style={{
                          ['--h' as string]: `${Math.max(pct, 4)}%`,
                          animationDelay: `${index * 22}ms`
                        }}
                      />
                    )}
                  </div>
                  <span>{entry.hour % 3 === 0 ? String(entry.hour).padStart(2, '0') : ''}</span>
                </div>
              );
            })}
          </div>
        </section>
      </div>

      <div className="review-lower">
        <section className="panel review-tasks-card">
          <div className="review-card-head">
            <div className="review-card-title">
              <SettingsIcon size={18} />
              <h3>任务预估校准</h3>
            </div>
            <span>{report ? `已完成 ${report.tasksDone}/${report.tasksTotal}` : ''}</span>
          </div>
          {topTasks.length === 0 ? (
            <p className="review-empty">还没有任务，先到首页创建一条吧。</p>
          ) : (
            <div className="review-task-list">
              {topTasks.map((task) => (
                <article className="review-task-row" key={task.id}>
                  <div className="review-task-main">
                    <strong>{task.title}</strong>
                    <span>{task.completedPomodoros} / {task.estimatedPomodoros} 番茄</span>
                  </div>
                  <span className={`review-bias ${biasClass(task)}`}>{biasLabel(task)}</span>
                </article>
              ))}
            </div>
          )}
        </section>

        <section className="panel review-achievements-card">
          <div className="review-card-head">
            <div className="review-card-title">
              <Sparkles size={18} />
              <h3>成就墙</h3>
            </div>
            <span>{achievements ? `连续 ${achievements.streakDays} 天` : ''}</span>
          </div>
          <div className="review-streak">
            <div>
              <strong><AnimatedNumber value={achievements?.streakDays ?? 0} /></strong>
              <span>当前连续</span>
            </div>
            <div>
              <strong><AnimatedNumber value={achievements?.longestStreakDays ?? 0} /></strong>
              <span>最长连续</span>
            </div>
            <div>
              <strong><AnimatedNumber value={achievements?.totalPomodoros ?? 0} /></strong>
              <span>累计番茄</span>
            </div>
          </div>
          <div className="review-badges">
            {(achievements?.items ?? []).map((badge: Achievement, index) => (
              <article
                key={badge.code}
                className={`review-badge ${badge.unlocked ? 'unlocked' : 'locked'}`}
                title={badge.description}
                style={{ animationDelay: `${Math.min(index, 14) * 35}ms` }}
              >
                <span className="review-badge-icon" aria-hidden="true">{badgeEmojiFor(badge.code)}</span>
                <strong>{badge.title}</strong>
                {badge.unlocked ? (
                  <small>{badge.unlockedAt ? `${String(badge.unlockedAt).slice(0, 10)} 解锁` : '已解锁'}</small>
                ) : (
                  <>
                    <small>{badge.progress}/{badge.target}</small>
                    <span className="review-badge-bar">
                      <span
                        style={{
                          ['--w' as string]: `${Math.min(100, Math.round((badge.progress / Math.max(1, badge.target)) * 100))}%`,
                          animationDelay: `${Math.min(index, 14) * 35 + 120}ms`
                        }}
                      />
                    </span>
                  </>
                )}
              </article>
            ))}
          </div>
        </section>
      </div>
    </section>
  );
}
