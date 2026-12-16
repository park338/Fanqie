package cn.fanqie.pomodoro.dto;

import cn.fanqie.pomodoro.domain.PlanDraftStatus;
import cn.fanqie.pomodoro.domain.ScheduleSource;
import cn.fanqie.pomodoro.domain.ScheduleStatus;
import cn.fanqie.pomodoro.domain.TimerMode;
import cn.fanqie.pomodoro.domain.TimerRunStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class ApiDtos {
    private ApiDtos() {
    }

    public record SettingsResponse(
            int workMinutes,
            int shortBreakMinutes,
            int longBreakMinutes,
            int longBreakInterval,
            boolean notificationsEnabled,
            String alarmSound,
            boolean alarmRepeat,
            int alarmVolume,
            String theme,
            boolean overtimeEnabled,
            boolean autoStartNext
    ) {
    }

    public record SettingsUpdateRequest(
            @Min(1) @Max(180) int workMinutes,
            @Min(1) @Max(180) int shortBreakMinutes,
            @Min(1) @Max(180) int longBreakMinutes,
            @Min(1) @Max(12) int longBreakInterval,
            boolean notificationsEnabled,
            @NotBlank @Size(max = 128) String alarmSound,
            boolean alarmRepeat,
            @Min(0) @Max(100) int alarmVolume,
            @NotBlank @Size(max = 32) String theme,
            boolean overtimeEnabled,
            boolean autoStartNext
    ) {
        /** Backwards-compatible constructor: older callers keep the advanced modes off. */
        public SettingsUpdateRequest(
                int workMinutes,
                int shortBreakMinutes,
                int longBreakMinutes,
                int longBreakInterval,
                boolean notificationsEnabled,
                String alarmSound,
                boolean alarmRepeat,
                int alarmVolume,
                String theme
        ) {
            this(workMinutes, shortBreakMinutes, longBreakMinutes, longBreakInterval,
                    notificationsEnabled, alarmSound, alarmRepeat, alarmVolume, theme, false, false);
        }
    }

    public record TaskDto(
            Long id,
            String title,
            int estimatedPomodoros,
            int completedPomodoros,
            boolean done,
            boolean active,
            int sortOrder,
            String course,
            String taskType,
            int priority,
            LocalDate dueDate,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
    }

    public record CreateTaskRequest(
            @NotBlank @Size(max = 255) String title,
            @Min(0) @Max(100) int estimatedPomodoros,
            @Size(max = 120) String course,
            @Size(max = 32) String taskType,
            @Min(1) @Max(3) int priority,
            LocalDate dueDate
    ) {
        public CreateTaskRequest(String title, int estimatedPomodoros) {
            this(title, estimatedPomodoros, null, null, 2, null);
        }
    }

    public record UpdateTaskRequest(
            @Size(max = 255) String title,
            @Min(0) @Max(100) Integer estimatedPomodoros,
            @Min(0) @Max(100) Integer completedPomodoros,
            Boolean done,
            Boolean active,
            Integer sortOrder,
            @Size(max = 120) String course,
            @Size(max = 32) String taskType,
            @Min(1) @Max(3) Integer priority,
            LocalDate dueDate
    ) {
        public UpdateTaskRequest(String title, Integer estimatedPomodoros, Integer completedPomodoros, Boolean done, Boolean active, Integer sortOrder) {
            this(title, estimatedPomodoros, completedPomodoros, done, active, sortOrder, null, null, null, null);
        }
    }

    public record ReorderTasksRequest(@NotNull List<Long> taskIds) {
    }

    public record TimerStateDto(
            TimerMode mode,
            TimerRunStatus status,
            int totalSeconds,
            int remainingSeconds,
            int overtimeSeconds,
            Long sessionId,
            Long activeTaskId,
            String activeTaskTitle,
            int completedPomodorosToday,
            String hint
    ) {
    }

    public record TimerStartRequest(TimerMode mode) {
    }

    public record ScheduleItemDto(
            Long id,
            String title,
            LocalDateTime startAt,
            LocalDateTime endAt,
            ScheduleStatus status,
            ScheduleSource source,
            Long taskId,
            String taskTitle,
            String notes
    ) {
        public ScheduleItemDto(
                Long id,
                String title,
                LocalDateTime startAt,
                LocalDateTime endAt,
                ScheduleStatus status,
                ScheduleSource source,
                Long taskId,
                String notes
        ) {
            this(id, title, startAt, endAt, status, source, taskId, null, notes);
        }
    }

    public record ScheduleUpsertRequest(
            @NotBlank @Size(max = 255) String title,
            @NotNull LocalDateTime startAt,
            @NotNull LocalDateTime endAt,
            ScheduleStatus status,
            ScheduleSource source,
            Long taskId,
            @Size(max = 2000) String notes
    ) {
    }

    public record AuthUserDto(Long id, String username, String nickname) {
    }

    public record RegisterRequest(
            @NotBlank @Size(min = 3, max = 64) String username,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(max = 64) String nickname
    ) {
    }

    public record LoginRequest(
            @NotBlank String username,
            @NotBlank String password
    ) {
    }

    public record ProfileUpdateRequest(@NotBlank @Size(max = 64) String nickname) {
    }

    public record PasswordUpdateRequest(
            @NotBlank String currentPassword,
            @NotBlank @Size(min = 8, max = 72) String newPassword
    ) {
    }

    public record StatsResponse(
            long completedPomodorosToday,
            long sessionsToday,
            long interruptionsToday,
            int unfinishedTasks,
            List<TimerSessionSummary> recentSessions
    ) {
    }

    public record DailyStatsDto(
            LocalDate date,
            long completedPomodoros,
            long sessions,
            long interruptions,
            int focusMinutes
    ) {
    }

    public record StatsTrendResponse(List<DailyStatsDto> days) {
    }

    /** One hour bucket of the daily focus rhythm; hour is 0-23 in server local time. */
    public record HourlyFocusDto(int hour, int focusMinutes) {
    }

    /** Estimated vs actual pomodoros for one task, used by the review page. */
    public record TaskEstimateDto(
            Long id,
            String title,
            int estimatedPomodoros,
            int completedPomodoros,
            boolean done,
            int deviationPercent
    ) {
    }

    public record StatsReportResponse(
            String range,
            LocalDate from,
            LocalDate to,
            long completedPomodoros,
            int focusMinutes,
            long sessions,
            long interruptions,
            int activeDays,
            int bestHour,
            int bestHourMinutes,
            long tasksDone,
            long tasksTotal,
            List<DailyStatsDto> days,
            List<HourlyFocusDto> hours,
            List<TaskEstimateDto> tasks
    ) {
    }

    public record AchievementDto(
            String code,
            String title,
            String description,
            String category,
            boolean unlocked,
            LocalDateTime unlockedAt,
            int progress,
            int target
    ) {
    }

    public record AchievementsResponse(
            int streakDays,
            int longestStreakDays,
            long totalPomodoros,
            List<AchievementDto> items
    ) {
    }

    public record CreateInterruptionRequest(
            @Size(max = 500) String note,
            Long taskId
    ) {
    }

    public record InterruptionDto(
            Long id,
            String note,
            Long taskId,
            String taskTitle,
            Long timerSessionId,
            LocalDateTime occurredAt
    ) {
    }

    public record TimerSessionSummary(
            Long id,
            TimerMode mode,
            String status,
            String taskTitle,
            LocalDateTime startedAt,
            LocalDateTime endedAt,
            int elapsedSeconds
    ) {
    }

    public record AgentAdviceRequest(@Size(max = 2000) String question) {
    }

    public record ScheduleBlockDto(
            @NotBlank @Size(max = 255) String title,
            @NotNull LocalDateTime startAt,
            @NotNull LocalDateTime endAt,
            String notes,
            Long taskId
    ) {
    }

    public record AgentAdviceResponse(
            Long conversationId,
            String advice,
            String reasoningSummary,
            List<String> warnings
    ) {
    }

    public record AgentPlanResponse(
            Long draftId,
            String title,
            String advice,
            String reasoningSummary,
            List<ScheduleBlockDto> blocks,
            List<String> warnings
    ) {
    }

    public record TimeMasterHabitsDto(
            @NotBlank @Size(max = 32) String energy,
            @NotBlank @Size(max = 32) String focusStyle,
            @NotBlank @Size(max = 32) String restPattern,
            @NotBlank @Size(max = 32) String reviewPreference
    ) {
    }

    public record TimeMasterPlanRequest(
            @NotBlank @Size(max = 255) String taskTitle,
            @NotBlank @Size(max = 2000) String taskContent,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            @Min(25) @Max(360) int dailyMinutes,
            @Valid @NotNull TimeMasterHabitsDto habits
    ) {
    }

    public record TimeMasterForecastPointDto(
            @NotNull LocalDate date,
            @Min(1) int day,
            @Min(0) @Max(100) int value,
            @NotBlank @Size(max = 64) String phaseId
    ) {
    }

    public record TimeMasterDailyPlanDto(
            @NotNull LocalDate date,
            @NotBlank @Size(max = 255) String title,
            @Min(1) @Max(360) int focusMinutes,
            @NotBlank @Size(max = 32) String timeBlock,
            List<String> checklist,
            @NotBlank @Size(max = 255) String scheduleTitle,
            @Size(max = 2000) String scheduleNotes
    ) {
    }

    public record TimeMasterPhaseDto(
            @NotBlank @Size(max = 64) String id,
            @NotBlank @Size(max = 80) String name,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            @NotBlank @Size(max = 500) String objective,
            List<TimeMasterDailyPlanDto> dailyPlans,
            List<TimeMasterForecastPointDto> forecast
    ) {
    }

    public record TimeMasterPlanResponse(
            @NotBlank @Size(max = 255) String title,
            @NotBlank @Size(max = 2000) String summary,
            @Min(1) int totalDays,
            @Min(25) @Max(360) int dailyMinutes,
            @NotNull TimeMasterHabitsDto habits,
            List<TimeMasterPhaseDto> phases,
            List<TimeMasterForecastPointDto> forecast,
            @NotBlank @Size(max = 2000) String rationale,
            List<String> warnings
    ) {
    }

    public record AgentPlanDraftDto(
            Long draftId,
            PlanDraftStatus status,
            String title,
            String advice,
            String reasoningSummary,
            LocalDateTime createdAt,
            LocalDateTime appliedAt
    ) {
    }

    public record ScheduleBlockPreviewDto(
            int index,
            ScheduleBlockDto block,
            boolean conflict,
            String conflictMessage
    ) {
    }

    public record AgentPlanPreviewResponse(
            Long draftId,
            List<ScheduleBlockPreviewDto> blocks
    ) {
    }

    public record ApplyPlanRequest(List<Integer> blockIndexes) {
    }
}
