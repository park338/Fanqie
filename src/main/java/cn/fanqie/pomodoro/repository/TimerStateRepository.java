package cn.fanqie.pomodoro.repository;

import cn.fanqie.pomodoro.domain.TimerRunStatus;
import cn.fanqie.pomodoro.entity.TimerStateEntity;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TimerStateRepository extends JpaRepository<TimerStateEntity, String> {
    Optional<TimerStateEntity> findByUserId(Long userId);

    /**
     * Row lock that serialises timer mutations per user across threads, and across
     * instances once the app is scaled out (an in-JVM lock could not do that).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select state from TimerStateEntity state where state.user.id = :userId")
    Optional<TimerStateEntity> findLockedByUserId(@Param("userId") Long userId);

    @Modifying
    @Query(value = """
            INSERT INTO timer_states
                (id, user_id, mode, status, total_seconds, elapsed_seconds, session_id,
                 last_started_at, created_at, updated_at)
            SELECT CONCAT('user-', :userId), id, :mode, :status, :totalSeconds, 0, NULL,
                   NULL, :now, :now
            FROM users WHERE id = :userId
            ON DUPLICATE KEY UPDATE id = timer_states.id
            """, nativeQuery = true)
    int insertInitialIfAbsent(
            @Param("userId") Long userId,
            @Param("mode") String mode,
            @Param("status") String status,
            @Param("totalSeconds") int totalSeconds,
            @Param("now") LocalDateTime now
    );

    @Query("select state.user.id from TimerStateEntity state where state.status = :status and state.lastStartedAt is not null")
    List<Long> findUserIdsByStatus(@Param("status") TimerRunStatus status);
}
