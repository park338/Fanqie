package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.domain.SessionStatus;
import cn.fanqie.pomodoro.domain.TimerMode;
import cn.fanqie.pomodoro.dto.ApiDtos.DailyStatsDto;
import cn.fanqie.pomodoro.dto.ApiDtos.HourlyFocusDto;
import cn.fanqie.pomodoro.dto.ApiDtos.StatsReportResponse;
import cn.fanqie.pomodoro.dto.ApiDtos.StatsResponse;
import cn.fanqie.pomodoro.dto.ApiDtos.StatsTrendResponse;
import cn.fanqie.pomodoro.dto.ApiDtos.TaskDto;
import cn.fanqie.pomodoro.dto.ApiDtos.TaskEstimateDto;
import cn.fanqie.pomodoro.dto.ApiDtos.TimerSessionSummary;
import cn.fanqie.pomodoro.entity.TimerSessionEntity;
import cn.fanqie.pomodoro.repository.InterruptionRepository;
import cn.fanqie.pomodoro.repository.TimerSessionRepository;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
        return completedPomodorosToday(UserContext.requireUserId());
    }

    @Transactional(readOnly = true)
    public long completedPomodorosToday(Long userId) {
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

    /**
     * Period report for the review page.
     * range: WEEK (Monday..Sunday containing today), MONTH (current natural month) or
     * LAST30 (the last 30 days including today). Focus minutes only count POMODORO
     * sessions so short breaks are not billed as focus time.
     */
    @Transactional(readOnly = true)
    public StatsReportResponse report(String range) {
        Long userId = UserContext.requireUserId();
        LocalDate today = LocalDate.now(clock);
        String normalized;
        LocalDate from;
        LocalDate to;
        String raw = range == null ? "WEEK" : range.trim().toUpperCase(Locale.ROOT);
        switch (raw) {
            case "MONTH" -> {
                normalized = "MONTH";
                from = today.withDayOfMonth(1);
                to = today.withDayOfMonth(today.lengthOfMonth());
            }
            case "LAST30" -> {
                normalized = "LAST30";
                from = today.minusDays(29);
                to = today;
            }
            default -> {
                normalized = "WEEK";
                from = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                to = from.plusDays(6);
            }
        }
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();
        List<TimerSessionEntity> sessions = timerSessions.findByUserIdAndStartedAtBetweenOrderByStartedAtDesc(userId, start, end);
        var periodInterruptions = interruptions.findByUserIdAndOccurredAtBetweenOrderByOccurredAtDesc(userId, start, end);

        Map<LocalDate, long[]> daily = new LinkedHashMap<>();
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            daily.put(date, new long[] {0, 0, 0, 0}); // completed, sessions, interruptions, focusSeconds
        }
        int[] hourSeconds = new int[24];
        long completedPomodoros = 0;
        int focusSeconds = 0;
        for (TimerSessionEntity session : sessions) {
            LocalDate date = session.getStartedAt().toLocalDate();
            long[] bucket = daily.get(date);
            if (bucket == null) {
                continue;
            }
            bucket[1]++;
            if (session.getMode() == TimerMode.POMODORO) {
                bucket[3] += session.getElapsedSeconds();
                focusSeconds += session.getElapsedSeconds();
                hourSeconds[session.getStartedAt().getHour()] += session.getElapsedSeconds();
                if (session.getStatus() == SessionStatus.COMPLETED) {
                    bucket[0]++;
                    completedPomodoros++;
                }
            }
        }
        for (var interruption : periodInterruptions) {
            long[] bucket = daily.get(interruption.getOccurredAt().toLocalDate());
            if (bucket != null) {
                bucket[2]++;
            }
        }

        int activeDays = 0;
        List<DailyStatsDto> days = new ArrayList<>();
        for (Map.Entry<LocalDate, long[]> entry : daily.entrySet()) {
            long[] bucket = entry.getValue();
            if (bucket[3] > 0) {
                activeDays++;
            }
            days.add(new DailyStatsDto(entry.getKey(), bucket[0], bucket[1], bucket[2], (int) (bucket[3] / 60)));
        }

        int bestHour = -1;
        int bestSeconds = 0;
        List<HourlyFocusDto> hours = new ArrayList<>(24);
        for (int hour = 0; hour < 24; hour++) {
            hours.add(new HourlyFocusDto(hour, hourSeconds[hour] / 60));
            if (hourSeconds[hour] > bestSeconds) {
                bestSeconds = hourSeconds[hour];
                bestHour = hour;
            }
        }

        List<TaskDto> allTasks = tasks.list();
        List<TaskEstimateDto> taskEstimates = allTasks.stream().map(task -> {
            int deviation = task.estimatedPomodoros() <= 0
                    ? 0
                    : (int) Math.round((task.completedPomodoros() - task.estimatedPomodoros()) * 100.0 / task.estimatedPomodoros());
            return new TaskEstimateDto(
                    task.id(),
                    task.title(),
                    task.estimatedPomodoros(),
                    task.completedPomodoros(),
                    task.done(),
                    deviation
            );
        }).toList();
        long tasksDone = allTasks.stream().filter(TaskDto::done).count();

        return new StatsReportResponse(
                normalized,
                from,
                to,
                completedPomodoros,
                focusSeconds / 60,
                sessions.size(),
                periodInterruptions.size(),
                activeDays,
                bestHour,
                bestSeconds / 60,
                tasksDone,
                allTasks.size(),
                days,
                hours,
                taskEstimates
        );
    }

    /** CSV export: daily rows plus a totals line, UTF-8 BOM is added by the controller. */
    public String reportCsv(StatsReportResponse report) {
        StringBuilder csv = new StringBuilder();
        csv.append("日期,完成番茄,计时段数,打断次数,专注分钟\n");
        for (DailyStatsDto day : report.days()) {
            csv.append(day.date()).append(',')
                    .append(day.completedPomodoros()).append(',')
                    .append(day.sessions()).append(',')
                    .append(day.interruptions()).append(',')
                    .append(day.focusMinutes()).append('\n');
        }
        csv.append("合计,").append(report.completedPomodoros()).append(',')
                .append(report.sessions()).append(',')
                .append(report.interruptions()).append(',')
                .append(report.focusMinutes()).append('\n');
        return csv.toString();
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
