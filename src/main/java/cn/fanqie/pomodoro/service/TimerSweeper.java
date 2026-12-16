package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.domain.TimerRunStatus;
import cn.fanqie.pomodoro.repository.TimerStateRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * The browser is the only thing that used to call {@code /api/timer/complete}. If a tab
 * was closed or the laptop went to sleep the session stayed RUNNING forever, so the
 * pomodoro never counted towards the task, the daily stats or the streak.
 * This sweeper settles those timers on the server, honouring the same state machine.
 */
@Component
public class TimerSweeper {
    private static final Logger log = LoggerFactory.getLogger(TimerSweeper.class);

    private final TimerStateRepository timerStates;
    private final TimerService timerService;

    public TimerSweeper(TimerStateRepository timerStates, TimerService timerService) {
        this.timerStates = timerStates;
        this.timerService = timerService;
    }

    @Scheduled(
            fixedDelayString = "${fanqie.timer.sweep-interval-ms:30000}",
            initialDelayString = "${fanqie.timer.sweep-initial-delay-ms:15000}"
    )
    public void sweep() {
        List<Long> userIds = timerStates.findUserIdsByStatus(TimerRunStatus.PLAYING);
        int settled = 0;
        for (Long userId : userIds) {
            try {
                if (timerService.settleExpired(userId)) {
                    settled++;
                }
            } catch (RuntimeException ex) {
                // One broken row must not stop the sweep for everybody else.
                log.warn("结算用户 {} 的计时状态失败: {}", userId, ex.toString());
            }
        }
        if (settled > 0) {
            log.info("已自动结算 {} 个超时未结束的番茄计时", settled);
        }
    }
}
