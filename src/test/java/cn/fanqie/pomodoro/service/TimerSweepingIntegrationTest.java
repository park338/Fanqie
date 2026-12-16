package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.domain.SessionStatus;
import cn.fanqie.pomodoro.domain.TimerMode;
import cn.fanqie.pomodoro.domain.TimerRunStatus;
import cn.fanqie.pomodoro.dto.ApiDtos.CreateTaskRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.SettingsUpdateRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.TimerStartRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.TimerStateDto;
import cn.fanqie.pomodoro.entity.TimerSessionEntity;
import cn.fanqie.pomodoro.entity.TimerStateEntity;
import cn.fanqie.pomodoro.repository.TaskRepository;
import cn.fanqie.pomodoro.repository.TimerSessionRepository;
import cn.fanqie.pomodoro.repository.TimerStateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The timer used to stop only when the browser called /api/timer/complete. These tests
 * cover the server side settlement for a tab that was closed or put to sleep.
 */
@SpringBootTest
@ActiveProfiles("test")
class TimerSweepingIntegrationTest extends AuthenticatedIntegrationTest {
    @Autowired
    TimerService timerService;

    @Autowired
    TaskService taskService;

    @Autowired
    SettingsService settingsService;

    @Autowired
    TimerStateRepository timerStates;

    @Autowired
    TimerSessionRepository timerSessions;

    @Autowired
    TaskRepository tasks;

    @Autowired
    TimerSweeper timerSweeper;

    @BeforeEach
    void clean() {
        timerService.reset();
        timerSessions.deleteAll();
        tasks.deleteAll();
        settingsService.update(new SettingsUpdateRequest(25, 5, 15, 4, false, "simple-notification", false, 50, "system"));
    }

    @Test
    void settlesAPomodoroThatExpiredWhileTheBrowserWasClosed() {
        taskService.create(new CreateTaskRequest("整理笔记", 1));
        TimerStateDto started = timerService.start(new TimerStartRequest(TimerMode.POMODORO));
        expireCurrentTimer();

        assertThat(timerService.settleExpired(testUser.getId())).isTrue();

        TimerStateDto after = timerService.current();
        assertThat(after.status()).isEqualTo(TimerRunStatus.NEW);
        assertThat(after.mode()).isEqualTo(TimerMode.SHORT_BREAK);
        assertThat(taskService.list().getFirst().completedPomodoros()).isEqualTo(1);

        TimerSessionEntity session = timerSessions.findById(started.sessionId()).orElseThrow();
        assertThat(session.getStatus()).isEqualTo(SessionStatus.COMPLETED);
        assertThat(session.getCompletionReason()).isEqualTo("AUTO_COMPLETED");
        assertThat(session.getElapsedSeconds()).isEqualTo(session.getPlannedSeconds());
    }

    @Test
    void leavesARunningTimerAloneBeforeItsDeadline() {
        timerService.start(new TimerStartRequest(TimerMode.POMODORO));

        assertThat(timerService.settleExpired(testUser.getId())).isFalse();
        assertThat(timerService.current().status()).isEqualTo(TimerRunStatus.PLAYING);
    }

    @Test
    void aLateCompleteFromTheClosedTabDoesNotSkipTheBreak() {
        taskService.create(new CreateTaskRequest("整理笔记", 1));
        timerService.start(new TimerStartRequest(TimerMode.POMODORO));
        expireCurrentTimer();
        timerService.settleExpired(testUser.getId());

        TimerStateDto late = timerService.complete();

        assertThat(late.mode()).isEqualTo(TimerMode.SHORT_BREAK);
        assertThat(late.status()).isEqualTo(TimerRunStatus.NEW);
        assertThat(taskService.list().getFirst().completedPomodoros()).isEqualTo(1);
    }

    @Test
    void sweeperScansPlayingTimersWithoutARequestContext() {
        timerService.start(new TimerStartRequest(TimerMode.POMODORO));
        expireCurrentTimer();

        assertThat(timerStates.findUserIdsByStatus(TimerRunStatus.PLAYING)).contains(testUser.getId());
        assertThat(timerService.settleExpired(testUser.getId())).isTrue();
        assertThat(timerStates.findUserIdsByStatus(TimerRunStatus.PLAYING)).doesNotContain(testUser.getId());
    }

    @Test
    void scheduledSweepSettlesExpiredTimersOfEveryUser() {
        timerService.start(new TimerStartRequest(TimerMode.POMODORO));
        expireCurrentTimer();

        timerSweeper.sweep();

        assertThat(timerService.current().status()).isEqualTo(TimerRunStatus.NEW);
        TimerSessionEntity session = timerSessions.findAll().stream()
                .filter(candidate -> candidate.getUser().getId().equals(testUser.getId()))
                .findFirst()
                .orElseThrow();
        assertThat(session.getCompletionReason()).isEqualTo("AUTO_COMPLETED");
    }

    /** Moves the persisted start time far enough into the past that the countdown is over. */
    private void expireCurrentTimer() {
        TimerStateEntity state = timerStates.findByUserId(testUser.getId()).orElseThrow();
        state.setLastStartedAt(state.getLastStartedAt().minusSeconds(state.getTotalSeconds() + 30L));
        timerStates.saveAndFlush(state);
    }
}
