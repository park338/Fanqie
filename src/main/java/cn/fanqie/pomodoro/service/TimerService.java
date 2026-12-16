package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.domain.SessionStatus;
import cn.fanqie.pomodoro.domain.TimerMode;
import cn.fanqie.pomodoro.domain.TimerRunStatus;
import cn.fanqie.pomodoro.dto.ApiDtos.TimerStartRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.TimerStateDto;
import cn.fanqie.pomodoro.entity.SettingEntity;
import cn.fanqie.pomodoro.entity.TaskEntity;
import cn.fanqie.pomodoro.entity.TimerSessionEntity;
import cn.fanqie.pomodoro.entity.TimerStateEntity;
import cn.fanqie.pomodoro.repository.TimerSessionRepository;
import cn.fanqie.pomodoro.repository.TimerStateRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Timer state machine. Mutations take a per-user row lock ({@code SELECT ... FOR UPDATE})
 * instead of a JVM-wide {@code synchronized}, so different users no longer queue behind
 * each other and two tabs of the same user cannot lose an update.
 *
 * <p>Two optional modes (both off by default):
 * <ul>
 *   <li>{@code overtimeEnabled}: reaching the planned duration keeps the session running
 *       as overtime (up to {@link #OVERTIME_CAP_SECONDS}); the sweeper no longer ends it
 *       early, the user stops it with "完成".</li>
 *   <li>{@code autoStartNext}: after a completed session the next phase starts immediately.</li>
 * </ul>
 */
@Service
public class TimerService {
    private static final String AUTO_COMPLETED_REASON = "AUTO_COMPLETED";
    /** Upper bound for overtime so a forgotten tab cannot grow a session forever. */
    private static final int OVERTIME_CAP_SECONDS = 3600;

    private final SettingsService settingsService;
    private final TaskService taskService;
    private final TimerSessionRepository timerSessions;
    private final TimerStateRepository timerStates;
    private final StatsService statsService;
    private final Clock clock;
    private final AuthService auth;

    public TimerService(
            SettingsService settingsService,
            TaskService taskService,
            TimerSessionRepository timerSessions,
            TimerStateRepository timerStates,
            StatsService statsService,
            Clock clock,
            AuthService auth
    ) {
        this.settingsService = settingsService;
        this.taskService = taskService;
        this.timerSessions = timerSessions;
        this.timerStates = timerStates;
        this.statsService = statsService;
        this.clock = clock;
        this.auth = auth;
    }

    @Transactional
    public TimerStateDto current() {
        TimerStateEntity state = getOrCreateState(false);
        return toDto(state, "准备好就开始一个番茄。");
    }

    @Transactional
    public TimerStateDto start(TimerStartRequest request) {
        TimerStateEntity state = getOrCreateState(true);
        if (state.getStatus() == TimerRunStatus.PLAYING) {
            return toDto(state, "已经在专注中。");
        }
        if (request != null && request.mode() != null && state.getStatus() == TimerRunStatus.NEW) {
            resetForMode(state, request.mode());
        }
        LocalDateTime now = now();
        if (state.getSessionId() == null) {
            TimerSessionEntity session = new TimerSessionEntity();
            session.setMode(state.getMode());
            session.setUser(auth.require(UserContext.requireUserId()));
            session.setStatus(SessionStatus.RUNNING);
            session.setTask(taskService.activeTaskOrNull());
            session.setStartedAt(now);
            session.setPlannedSeconds(state.getTotalSeconds());
            session.setElapsedSeconds(state.getElapsedSeconds());
            session.setCreatedAt(now);
            session.setUpdatedAt(now);
            state.setSessionId(timerSessions.save(session).getId());
        } else {
            TimerSessionEntity session = requireSession(state.getSessionId());
            session.setStatus(SessionStatus.RUNNING);
            session.touch(now);
        }
        state.setStatus(TimerRunStatus.PLAYING);
        state.setLastStartedAt(now);
        state.touch(now);
        return toDto(state, state.getMode() == TimerMode.POMODORO ? "小茄陪你盯住这一段。" : "休息也是计划的一部分。");
    }

    @Transactional
    public TimerStateDto pause() {
        TimerStateEntity state = getOrCreateState(true);
        if (state.getStatus() != TimerRunStatus.PLAYING) {
            return toDto(state, "当前没有运行中的计时。");
        }
        SettingEntity settings = settingsService.getOrCreate();
        captureElapsed(state, settings);
        state.setStatus(TimerRunStatus.PAUSED);
        state.touch(now());
        if (state.getSessionId() != null) {
            TimerSessionEntity session = requireSession(state.getSessionId());
            session.setStatus(SessionStatus.PAUSED);
            session.setElapsedSeconds(state.getElapsedSeconds());
            session.touch(now());
        }
        return toDto(state, "已暂停，回来后继续就好。");
    }

    @Transactional
    public TimerStateDto reset() {
        TimerStateEntity state = getOrCreateState(true);
        SettingEntity settings = settingsService.getOrCreate();
        captureElapsed(state, settings);
        closeOpenSession(state, SessionStatus.CANCELLED, "RESET");
        resetForMode(state, state.getMode(), settings);
        return toDto(state, "已重置当前计时。");
    }

    @Transactional
    public TimerStateDto skip() {
        TimerStateEntity state = getOrCreateState(true);
        SettingEntity settings = settingsService.getOrCreate();
        captureElapsed(state, settings);
        closeOpenSession(state, SessionStatus.SKIPPED, "SKIPPED");
        TimerMode next = state.getMode() == TimerMode.POMODORO ? TimerMode.SHORT_BREAK : TimerMode.POMODORO;
        resetForMode(state, next, settings);
        return toDto(state, "已跳到下一段。");
    }

    @Transactional
    public TimerStateDto complete() {
        TimerStateEntity state = getOrCreateState(true);
        if (state.getStatus() == TimerRunStatus.NEW) {
            // Already settled (or never started); re-advancing here would skip a whole phase.
            return toDto(state, "当前没有进行中的计时。");
        }
        SettingEntity settings = settingsService.getOrCreate();
        captureElapsed(state, settings);
        TimerMode completedMode = state.getMode();
        int plannedSeconds = state.getTotalSeconds();
        int workedSeconds = state.getElapsedSeconds();
        Long taskId = openSessionTaskId(state);
        closeOpenSession(state, SessionStatus.COMPLETED, "COMPLETED");
        TimerMode next = advanceAfterCompletion(state, completedMode, UserContext.requireUserId(), taskId, settings);
        boolean autoStarted = false;
        if (settings.isAutoStartNext()) {
            start(null);
            autoStarted = true;
        }
        int overtimeSeconds = Math.max(0, workedSeconds - plannedSeconds);
        String hint = autoStarted
                ? (state.getMode() == TimerMode.POMODORO ? "下一段专注已自动开始。" : "休息已自动开始，离开屏幕歇一会儿。")
                : completedMode == TimerMode.POMODORO
                    ? (overtimeSeconds > 0
                        ? "延时 " + (overtimeSeconds / 60) + " 分钟后完成，好好休息一下。"
                        : next == TimerMode.LONG_BREAK ? "四个番茄到手，安排一个长休息。" : "番茄完成，短休息一下。")
                    : "休息结束，可以回到任务了。";
        return toDto(state, hint);
    }

    @Transactional
    public Long activeSessionIdOrNull() {
        return getOrCreateState(true).getSessionId();
    }

    @Transactional
    public TimerStateDto startForTask(Long taskId) {
        TimerStateEntity state = getOrCreateState(true);
        if (state.getStatus() == TimerRunStatus.PLAYING) {
            return toDto(state, "已经在专注中。");
        }
        taskService.setActive(taskId);
        return start(new TimerStartRequest(TimerMode.POMODORO));
    }

    /**
     * Settles a timer whose countdown finished while the browser was closed.
     * With overtime enabled the session is only settled once the overtime cap is reached.
     *
     * @return {@code true} when the state machine was advanced
     */
    @Transactional
    public boolean settleExpired(Long userId) {
        Optional<TimerStateEntity> found = timerStates.findLockedByUserId(userId);
        if (found.isEmpty()) {
            return false;
        }
        TimerStateEntity state = found.get();
        if (state.getStatus() != TimerRunStatus.PLAYING) {
            return false;
        }
        SettingEntity settings = settingsService.find(userId).orElseGet(() -> SettingEntity.defaults(now()));
        int liveElapsed = liveElapsed(state);
        // Overtime is a focus-mode feature: breaks still end at their normal deadline.
        boolean overtime = settings.isOvertimeEnabled() && state.getMode() == TimerMode.POMODORO;
        int autoSettleAt = overtime
                ? state.getTotalSeconds() + OVERTIME_CAP_SECONDS
                : state.getTotalSeconds();
        if (liveElapsed < autoSettleAt) {
            return false;
        }
        captureElapsed(state, settings);
        TimerMode completedMode = state.getMode();
        Long taskId = openSessionTaskId(state);
        closeOpenSession(state, SessionStatus.COMPLETED, AUTO_COMPLETED_REASON, userId);
        advanceAfterCompletion(state, completedMode, userId, taskId, settings);
        // The sweeper never chains into auto-startNext: the user is away.
        return true;
    }

    private TimerMode advanceAfterCompletion(
            TimerStateEntity state,
            TimerMode completedMode,
            Long userId,
            Long taskId,
            SettingEntity settings
    ) {
        if (completedMode == TimerMode.POMODORO) {
            taskService.incrementPomodorosFor(userId, taskId);
            long completed = statsService.completedPomodorosToday(userId);
            TimerMode next = completed > 0 && completed % settings.getLongBreakInterval() == 0
                    ? TimerMode.LONG_BREAK
                    : TimerMode.SHORT_BREAK;
            resetForMode(state, next, settings);
            return next;
        }
        resetForMode(state, TimerMode.POMODORO, settings);
        return TimerMode.POMODORO;
    }

    private TimerStateDto toDto(TimerStateEntity state, String hint) {
        int remaining = remainingSeconds(state);
        int overtime = Math.max(0, liveElapsed(state) - state.getTotalSeconds());
        TaskEntity activeTask = taskService.activeTaskOrNull();
        return new TimerStateDto(
                state.getMode(),
                state.getStatus(),
                state.getTotalSeconds(),
                remaining,
                overtime,
                state.getSessionId(),
                activeTask == null ? null : activeTask.getId(),
                activeTask == null ? null : activeTask.getTitle(),
                (int) statsService.completedPomodorosToday(),
                hint
        );
    }

    private TimerStateEntity getOrCreateState(boolean forUpdate) {
        Long userId = UserContext.requireUserId();
        Optional<TimerStateEntity> existing = findState(userId, forUpdate);
        if (existing.isPresent()) {
            return existing.get();
        }
        SettingEntity settings = settingsService.getOrCreate();
        // The unique index on user_id makes a concurrent first request a no-op instead of a duplicate row.
        timerStates.insertInitialIfAbsent(
                userId,
                TimerMode.POMODORO.name(),
                TimerRunStatus.NEW.name(),
                settingsService.durationSeconds(settings, TimerMode.POMODORO),
                now()
        );
        // Locking read: under MySQL REPEATABLE READ a plain read may not see the row a
        // concurrent first request just committed (same trick as SettingsService).
        return timerStates.findLockedByUserId(userId)
                .orElseThrow(() -> new IllegalStateException("无法初始化用户计时状态"));
    }

    private Optional<TimerStateEntity> findState(Long userId, boolean forUpdate) {
        return forUpdate ? timerStates.findLockedByUserId(userId) : timerStates.findByUserId(userId);
    }

    private void resetForMode(TimerStateEntity state, TimerMode mode) {
        resetForMode(state, mode, settingsService.getOrCreate());
    }

    private void resetForMode(TimerStateEntity state, TimerMode mode, SettingEntity settings) {
        LocalDateTime now = now();
        state.setMode(mode);
        state.setStatus(TimerRunStatus.NEW);
        state.setTotalSeconds(settingsService.durationSeconds(settings, mode));
        state.setElapsedSeconds(0);
        state.setSessionId(null);
        state.setLastStartedAt(null);
        state.touch(now);
    }

    private int liveElapsed(TimerStateEntity state) {
        int elapsed = state.getElapsedSeconds();
        if (state.getStatus() == TimerRunStatus.PLAYING && state.getLastStartedAt() != null) {
            elapsed += secondsSince(state.getLastStartedAt(), now());
        }
        return elapsed;
    }

    private int remainingSeconds(TimerStateEntity state) {
        return Math.max(0, state.getTotalSeconds() - liveElapsed(state));
    }

    /**
     * Folds the wall-clock time since the last start into {@code elapsedSeconds}.
     * Without overtime the value is clamped to the planned duration; with overtime it
     * may grow up to {@link #OVERTIME_CAP_SECONDS} past it.
     */
    private void captureElapsed(TimerStateEntity state, SettingEntity settings) {
        if (state.getStatus() == TimerRunStatus.PLAYING && state.getLastStartedAt() != null) {
            LocalDateTime now = now();
            int elapsed = state.getElapsedSeconds() + secondsSince(state.getLastStartedAt(), now);
            int cap = settings.isOvertimeEnabled() && state.getMode() == TimerMode.POMODORO
                    ? state.getTotalSeconds() + OVERTIME_CAP_SECONDS
                    : state.getTotalSeconds();
            state.setElapsedSeconds(Math.min(elapsed, cap));
            state.setLastStartedAt(now);
            state.touch(now);
        }
    }

    private Long openSessionTaskId(TimerStateEntity state) {
        if (state.getSessionId() == null) {
            return null;
        }
        return timerSessions.findById(state.getSessionId())
                .map(session -> session.getTask() == null ? null : session.getTask().getId())
                .orElse(null);
    }

    private void closeOpenSession(TimerStateEntity state, SessionStatus status, String reason) {
        closeOpenSession(state, status, reason, null);
    }

    /**
     * @param userId owner of the session when there is no request context (the sweeper);
     *               {@code null} means "the logged-in user of this request"
     */
    private void closeOpenSession(TimerStateEntity state, SessionStatus status, String reason, Long userId) {
        if (state.getSessionId() == null) {
            return;
        }
        LocalDateTime now = now();
        TimerSessionEntity session = requireSession(state.getSessionId(), userId);
        session.setStatus(status);
        session.setElapsedSeconds(state.getElapsedSeconds());
        session.setEndedAt(now);
        session.setCompletionReason(reason);
        session.touch(now);
    }

    private TimerSessionEntity requireSession(Long sessionId) {
        return requireSession(sessionId, null);
    }

    private TimerSessionEntity requireSession(Long sessionId, Long ownerId) {
        Long userId = ownerId == null ? UserContext.requireUserId() : ownerId;
        return timerSessions.findById(sessionId)
                .filter(session -> session.getUser().getId().equals(userId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "计时会话不存在"));
    }

    private int secondsSince(LocalDateTime start, LocalDateTime end) {
        long seconds = Duration.between(start, end).getSeconds();
        return seconds < 0 ? 0 : (int) seconds;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
