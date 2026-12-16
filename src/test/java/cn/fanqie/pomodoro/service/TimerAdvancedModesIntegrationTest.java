package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.domain.TimerMode;
import cn.fanqie.pomodoro.domain.TimerRunStatus;
import cn.fanqie.pomodoro.dto.ApiDtos.CreateTaskRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.SettingsUpdateRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.TimerStartRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.TimerStateDto;
import cn.fanqie.pomodoro.entity.TimerStateEntity;
import cn.fanqie.pomodoro.repository.TimerSessionRepository;
import cn.fanqie.pomodoro.repository.TimerStateRepository;
import cn.fanqie.pomodoro.repository.TaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class TimerAdvancedModesIntegrationTest extends AuthenticatedIntegrationTest {
    @Autowired TimerService timerService;
    @Autowired SettingsService settingsService;
    @Autowired TaskService taskService;
    @Autowired TimerSessionRepository timerSessions;
    @Autowired TimerStateRepository timerStates;
    @Autowired TaskRepository tasks;

    @BeforeEach
    void clean() {
        timerService.reset();
        timerSessions.deleteAll();
        tasks.deleteAll();
        settingsService.update(new SettingsUpdateRequest(25, 5, 15, 4, false, "simple-notification", false, 50, "system",
                false, false));
    }

    @Test
    void overtimeKeepsRunningPastDeadlineAndCountsExtraSeconds() {
        settingsService.update(new SettingsUpdateRequest(25, 5, 15, 4, false, "simple-notification", false, 50, "system",
                true, false));
        taskService.create(new CreateTaskRequest("加班测试", 1));
        timerService.start(new TimerStartRequest(TimerMode.POMODORO));
        TimerStateEntity state = timerStates.findByUserId(testUser.getId()).orElseThrow();
        state.setLastStartedAt(java.time.LocalDateTime.now().minusSeconds(25 * 60 + 90));
        timerStates.saveAndFlush(state);

        assertThat(timerService.settleExpired(testUser.getId())).isFalse();
        TimerStateDto current = timerService.current();
        assertThat(current.status()).isEqualTo(TimerRunStatus.PLAYING);
        assertThat(current.remainingSeconds()).isZero();
        assertThat(current.overtimeSeconds()).isGreaterThanOrEqualTo(80);

        TimerStateDto done = timerService.complete();
        assertThat(done.status()).isEqualTo(TimerRunStatus.NEW);
        assertThat(done.hint()).contains("延时");
        assertThat(timerSessions.findAll()).anySatisfy(session -> {
            assertThat(session.getCompletionReason()).isEqualTo("COMPLETED");
            assertThat(session.getElapsedSeconds()).isGreaterThan(25 * 60);
        });
    }

    @Test
    void overtimeDoesNotExtendBreaks() {
        settingsService.update(new SettingsUpdateRequest(25, 5, 15, 4, false, "simple-notification", false, 50, "system",
                true, false));
        timerService.start(new TimerStartRequest(TimerMode.SHORT_BREAK));
        TimerStateEntity state = timerStates.findByUserId(testUser.getId()).orElseThrow();
        state.setLastStartedAt(java.time.LocalDateTime.now().minusSeconds(5 * 60 + 30));
        timerStates.saveAndFlush(state);

        assertThat(timerService.settleExpired(testUser.getId())).isTrue();
        assertThat(timerService.current().mode()).isEqualTo(TimerMode.POMODORO);
    }

    @Test
    void withoutOvertimeSweeperStillSettlesAtDeadline() {
        taskService.create(new CreateTaskRequest("普通模式", 1));
        timerService.start(new TimerStartRequest(TimerMode.POMODORO));
        TimerStateEntity state = timerStates.findByUserId(testUser.getId()).orElseThrow();
        state.setLastStartedAt(java.time.LocalDateTime.now().minusSeconds(25 * 60 + 5));
        timerStates.saveAndFlush(state);

        assertThat(timerService.settleExpired(testUser.getId())).isTrue();
        assertThat(timerService.current().status()).isEqualTo(TimerRunStatus.NEW);
        assertThat(timerService.current().mode()).isEqualTo(TimerMode.SHORT_BREAK);
    }

    @Test
    void autoStartNextBeginsTheBreakImmediatelyAfterCompletion() {
        settingsService.update(new SettingsUpdateRequest(25, 5, 15, 4, false, "simple-notification", false, 50, "system",
                false, true));
        taskService.create(new CreateTaskRequest("自动接续", 1));
        timerService.start(new TimerStartRequest(TimerMode.POMODORO));

        TimerStateDto next = timerService.complete();

        assertThat(next.status()).isEqualTo(TimerRunStatus.PLAYING);
        assertThat(next.mode()).isEqualTo(TimerMode.SHORT_BREAK);
        assertThat(next.sessionId()).isNotNull();
    }

    @Test
    void autoStartNextKeepsRunningCycleBackToPomodoro() {
        settingsService.update(new SettingsUpdateRequest(25, 5, 15, 4, false, "simple-notification", false, 50, "system",
                false, true));
        taskService.create(new CreateTaskRequest("循环", 2));
        timerService.start(new TimerStartRequest(TimerMode.POMODORO));
        timerService.complete();

        TimerStateDto next = timerService.complete();

        assertThat(next.status()).isEqualTo(TimerRunStatus.PLAYING);
        assertThat(next.mode()).isEqualTo(TimerMode.POMODORO);
    }
}
