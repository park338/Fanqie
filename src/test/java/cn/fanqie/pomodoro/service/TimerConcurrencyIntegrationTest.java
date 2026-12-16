package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.domain.SessionStatus;
import cn.fanqie.pomodoro.domain.TimerMode;
import cn.fanqie.pomodoro.domain.TimerRunStatus;
import cn.fanqie.pomodoro.dto.ApiDtos.SettingsUpdateRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.TimerStartRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.TimerStateDto;
import cn.fanqie.pomodoro.repository.TaskRepository;
import cn.fanqie.pomodoro.repository.TimerSessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Two tabs clicking "start" at the same moment used to be serialised by a JVM wide
 * {@code synchronized}. The per-user row lock must still keep exactly one open session.
 */
@SpringBootTest
@ActiveProfiles("test")
class TimerConcurrencyIntegrationTest extends AuthenticatedIntegrationTest {
    @Autowired
    TimerService timerService;

    @Autowired
    SettingsService settingsService;

    @Autowired
    TimerSessionRepository timerSessions;

    @Autowired
    TaskRepository tasks;

    @BeforeEach
    void clean() {
        timerService.reset();
        timerSessions.deleteAll();
        tasks.deleteAll();
        settingsService.update(new SettingsUpdateRequest(25, 5, 15, 4, false, "simple-notification", false, 50, "system"));
    }

    @Test
    void simultaneousStartsFromTheSameUserKeepOneOpenSession() throws Exception {
        int workers = 8;
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        CountDownLatch ready = new CountDownLatch(workers);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<TimerStateDto>> results = new ArrayList<>();
        try {
            for (int i = 0; i < workers; i++) {
                results.add(pool.submit(() -> {
                    loginAs(testUser.getId());
                    ready.countDown();
                    go.await(10, TimeUnit.SECONDS);
                    return timerService.start(new TimerStartRequest(TimerMode.POMODORO));
                }));
            }
            ready.await(10, TimeUnit.SECONDS);
            go.countDown();

            for (Future<TimerStateDto> result : results) {
                assertThat(result.get(30, TimeUnit.SECONDS).status()).isEqualTo(TimerRunStatus.PLAYING);
            }
        } finally {
            pool.shutdownNow();
        }

        long running = timerSessions.findAll().stream()
                .filter(session -> session.getUser().getId().equals(testUser.getId()))
                .filter(session -> session.getStatus() == SessionStatus.RUNNING)
                .count();
        assertThat(running).isEqualTo(1);
    }
}
