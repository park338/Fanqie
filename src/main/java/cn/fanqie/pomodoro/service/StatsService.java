package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.domain.SessionStatus;
import cn.fanqie.pomodoro.domain.TimerMode;
import cn.fanqie.pomodoro.dto.ApiDtos.DailyStatsDto;
import cn.fanqie.pomodoro.dto.ApiDtos.StatsResponse;
import cn.fanqie.pomodoro.dto.ApiDtos.StatsTrendResponse;
import cn.fanqie.pomodoro.dto.ApiDtos.TimerSessionSummary;
import cn.fanqie.pomodoro.entity.TimerSessionEntity;
import cn.fanqie.pomodoro.repository.InterruptionRepository;
import cn.fanqie.pomodoro.repository.TimerSessionRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StatsService {
    private final TimerSessionRepository timerSessions;
    private final InterruptionRepository interruptions;
    private final TaskService tasks;
    private final Clock clock;

    public StatsService(
            TimerSessionRepository timerSessions,
            InterruptionRepository interruptions,
            TaskService tasks,
            Clock clock
    ) {
        this.timerSessions = timerSessions;
        this.interruptions = interruptions;
        this.tasks = tasks;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public StatsResponse today() {
        Long userId = UserContext.requireUserId();
        LocalDateTime start = LocalDate.now(clock).atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        long completedPomodoros = completedPomodorosBetween(userId, start, end);
        long sessionsToday = timerSessions.findByUserIdAndStartedAtBetweenOrderByStartedAtDesc(userId, start, end).size();
        long interruptionsToday = interruptions.findByUserIdAndOccurredAtBetweenOrderByOccurredAtDesc(userId, start, end).size();
        return new StatsResponse(
                completedPomodoros,
                sessionsToday,
                interruptionsToday,
                tasks.unfinishedCount(),
                timerSessions.findTop10ByUserIdOrderByStartedAtDesc(userId).stream().map(this::toSummary).toList()
        );
    }

    @Transactional(readOnly = true)
    public long completedPomodorosToday() {
        Long userId = UserContext.requireUserId();
        LocalDateTime start = LocalDate.now(clock).atStartOfDay();
        return completedPomodorosBetween(userId, start, start.plusDays(1));
    }

    @Transactional(readOnly = true)
    public StatsTrendResponse trend(int days) {
        Long userId = UserContext.requireUserId();
        int safeDays = Math.max(1, Math.min(31, days));
        LocalDate endDate = LocalDate.now(clock);
        LocalDate startDate = endDate.minusDays(safeDays - 1L);
        List<DailyStatsDto> values = new ArrayList<>();
        for (int i = 0; i < safeDays; i++) {
            LocalDate date = startDate.plusDays(i);
            LocalDateTime start = date.atStartOfDay();
            LocalDateTime end = start.plusDays(1);
            List<TimerSessionEntity> sessions = timerSessions.findByUserIdAndStartedAtBetweenOrderByStartedAtDesc(userId, start, end);
            long interruptionsToday = interruptions.findByUserIdAndOccurredAtBetweenOrderByOccurredAtDesc(userId, start, end).size();
            int focusMinutes = sessions.stream()
                    .mapToInt(TimerSessionEntity::getElapsedSeconds)
                    .sum() / 60;
            values.add(new DailyStatsDto(
                    date,
                    completedPomodorosBetween(userId, start, end),
                    sessions.size(),
                    interruptionsToday,
                    focusMinutes
            ));
        }
        return new StatsTrendResponse(values);
    }

    private long completedPomodorosBetween(Long userId, LocalDateTime start, LocalDateTime end) {
        return timerSessions.countByUserIdAndModeAndStatusAndStartedAtBetween(
                userId,
                TimerMode.POMODORO,
                SessionStatus.COMPLETED,
                start,
                end
        );
    }

    private TimerSessionSummary toSummary(TimerSessionEntity entity) {
        return new TimerSessionSummary(
                entity.getId(),
                entity.getMode(),
                entity.getStatus().name(),
                entity.getTask() == null ? null : entity.getTask().getTitle(),
                entity.getStartedAt(),
                entity.getEndedAt(),
                entity.getElapsedSeconds()
        );
    }
}
