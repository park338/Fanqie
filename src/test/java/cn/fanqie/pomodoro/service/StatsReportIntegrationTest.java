package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.domain.SessionStatus;
import cn.fanqie.pomodoro.domain.TimerMode;
import cn.fanqie.pomodoro.dto.ApiDtos.AchievementsResponse;
import cn.fanqie.pomodoro.dto.ApiDtos.CreateTaskRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.SettingsUpdateRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.StatsReportResponse;
import cn.fanqie.pomodoro.dto.ApiDtos.TimerStartRequest;
import cn.fanqie.pomodoro.entity.TimerSessionEntity;
import cn.fanqie.pomodoro.entity.TimerStateEntity;
import cn.fanqie.pomodoro.repository.AchievementRepository;
import cn.fanqie.pomodoro.repository.AgentPlanDraftRepository;
import cn.fanqie.pomodoro.repository.ChatMessageRepository;
import cn.fanqie.pomodoro.repository.InterruptionRepository;
import cn.fanqie.pomodoro.repository.PrivateMessageRepository;
import cn.fanqie.pomodoro.repository.TaskRepository;
import cn.fanqie.pomodoro.repository.TimerSessionRepository;
import cn.fanqie.pomodoro.repository.TimerStateRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class StatsReportIntegrationTest extends AuthenticatedIntegrationTest {
    @Autowired StatsService statsService;
    @Autowired AchievementService achievementService;
    @Autowired TaskService taskService;
    @Autowired SettingsService settingsService;
    @Autowired TimerService timerService;
    @Autowired TimerSessionRepository timerSessions;
    @Autowired TimerStateRepository timerStates;
    @Autowired TaskRepository tasks;
    @Autowired AchievementRepository achievements;
    @Autowired AgentPlanDraftRepository planDrafts;
    @Autowired ChatMessageRepository chatMessages;
    @Autowired PrivateMessageRepository privateMessages;

    @BeforeEach
    void clean() {
        timerService.reset();
        timerSessions.deleteAll();
        tasks.deleteAll();
        achievements.deleteAll();
        settingsService.update(new SettingsUpdateRequest(25, 5, 15, 4, false, "simple-notification", false, 50, "system"));
    }

    @Test
    void weekReportCountsOnlyFocusTimeAndBinsByStartHour() {
        taskService.create(new CreateTaskRequest("写报告", 2));
        timerService.start(new TimerStartRequest(TimerMode.POMODORO));
        expire(withDate(LocalDate.now(), 28));
        timerService.settleExpired(testUser.getId());

        // A short break should not be billed as focus time.
        TimerSessionEntity breakSession = session(TimerMode.SHORT_BREAK, SessionStatus.COMPLETED, 5 * 60,
                withDate(LocalDate.now(), 10 * 60 + 5));
        timerSessions.save(breakSession);

        StatsReportResponse report = statsService.report("WEEK");

        assertThat(report.range()).isEqualTo("WEEK");
        assertThat(report.from().getDayOfWeek()).isEqualTo(java.time.DayOfWeek.MONDAY);
        assertThat(report.completedPomodoros()).isEqualTo(1);
        assertThat(report.focusMinutes()).isGreaterThanOrEqualTo(24);
        assertThat(report.days()).hasSize(7);
        assertThat(report.hours()).hasSize(24);
        assertThat(report.tasks()).anySatisfy(task -> {
            assertThat(task.title()).isEqualTo("写报告");
            assertThat(task.completedPomodoros()).isEqualTo(1);
        });
    }

    @Test
    void csvExportContainsDailyRowsAndTotals() {
        StatsReportResponse report = statsService.report("MONTH");
        String csv = statsService.reportCsv(report);

        assertThat(csv).startsWith("日期,完成番茄,计时段数,打断次数,专注分钟");
        assertThat(csv).contains("合计,");
        assertThat(csv.split("\n")).hasSize(report.days().size() + 2);
    }

    @Test
    void achievementsUnlockFirstPomodoroAndKeepLongestStreak() {
        AchievementsResponse first = achievementService.current();
        assertThat(first.streakDays()).isZero();
        assertThat(first.items()).hasSize(10);
        assertThat(first.items()).noneMatch(item -> item.unlocked());

        taskService.create(new CreateTaskRequest("复习", 1));
        timerService.start(new TimerStartRequest(TimerMode.POMODORO));
        expire(withDate(LocalDate.now(), 30));
        timerService.settleExpired(testUser.getId());

        AchievementsResponse after = achievementService.current();
        assertThat(after.totalPomodoros()).isEqualTo(1);
        assertThat(after.streakDays()).isEqualTo(1);
        assertThat(after.items()).filteredOn(item -> item.code().equals("FIRST_POMODORO"))
                .singleElement()
                .satisfies(item -> {
                    assertThat(item.unlocked()).isTrue();
                    assertThat(item.unlockedAt()).isNotNull();
                });
    }

    @Test
    void settingsExposeAdvancedTimerDefaultsAndPersistThem() {
        var defaults = settingsService.getSettings();
        assertThat(defaults.overtimeEnabled()).isFalse();
        assertThat(defaults.autoStartNext()).isFalse();

        var updated = settingsService.update(new SettingsUpdateRequest(25, 5, 15, 4, false,
                "simple-notification", false, 50, "system", true, true));
        assertThat(updated.overtimeEnabled()).isTrue();
        assertThat(updated.autoStartNext()).isTrue();
    }

    private void expire(LocalDateTime startedAt) {
        TimerStateEntity state = timerStates.findByUserId(testUser.getId()).orElseThrow();
        state.setLastStartedAt(startedAt);
        state.setElapsedSeconds(0);
        timerStates.saveAndFlush(state);
    }

    private LocalDateTime withDate(LocalDate date, int minutes) {
        return date.atStartOfDay().plusMinutes(minutes);
    }

    private TimerSessionEntity session(TimerMode mode, SessionStatus status, int elapsed, LocalDateTime startedAt) {
        TimerSessionEntity entity = new TimerSessionEntity();
        entity.setUser(testUser);
        entity.setMode(mode);
        entity.setStatus(status);
        entity.setStartedAt(startedAt);
        entity.setEndedAt(startedAt);
        entity.setPlannedSeconds(elapsed);
        entity.setElapsedSeconds(elapsed);
        entity.setCreatedAt(startedAt);
        entity.setUpdatedAt(startedAt);
        return entity;
    }
}
