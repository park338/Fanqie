package cn.fanqie.pomodoro.repository;

import cn.fanqie.pomodoro.domain.SessionStatus;
import cn.fanqie.pomodoro.domain.TimerMode;
import cn.fanqie.pomodoro.entity.TimerSessionEntity;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TimerSessionRepository extends JpaRepository<TimerSessionEntity, Long> {
    long countByUserIdAndModeAndStatusAndStartedAtBetween(Long userId, TimerMode mode, SessionStatus status, LocalDateTime start, LocalDateTime end);

    List<TimerSessionEntity> findTop10ByUserIdOrderByStartedAtDesc(Long userId);

    List<TimerSessionEntity> findByUserIdAndStartedAtBetweenOrderByStartedAtDesc(Long userId, LocalDateTime start, LocalDateTime end);

    /** All completed focus sessions of a user, oldest first (streak and achievement rules). */
    List<TimerSessionEntity> findByUserIdAndModeAndStatusOrderByStartedAtAsc(Long userId, TimerMode mode, SessionStatus status);
}
