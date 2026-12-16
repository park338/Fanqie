package cn.fanqie.pomodoro.repository;

import cn.fanqie.pomodoro.entity.AchievementEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AchievementRepository extends JpaRepository<AchievementEntity, Long> {
    List<AchievementEntity> findByUserId(Long userId);

    boolean existsByUserIdAndCode(Long userId, String code);
}
