package cn.fanqie.pomodoro.repository;

import cn.fanqie.pomodoro.entity.SettingEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Optional;

public interface SettingRepository extends JpaRepository<SettingEntity, String> {
    Optional<SettingEntity> findByUserId(Long userId);

    @Modifying
    @Query(value = """
            INSERT INTO settings
                (id, user_id, work_minutes, short_break_minutes, long_break_minutes,
                 long_break_interval, notifications_enabled, alarm_sound, alarm_repeat,
                 alarm_volume, theme, created_at, updated_at)
            SELECT CONCAT('user-', :userId), id, 25, 5, 15, 4, false,
                   'simple-notification', false, 50, 'system', :now, :now
            FROM users WHERE id = :userId
            ON DUPLICATE KEY UPDATE id = settings.id
            """, nativeQuery = true)
    int insertDefaultsIfAbsent(@Param("userId") Long userId, @Param("now") LocalDateTime now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select setting from SettingEntity setting where setting.user.id = :userId")
    Optional<SettingEntity> findInitializedByUserId(@Param("userId") Long userId);
}
