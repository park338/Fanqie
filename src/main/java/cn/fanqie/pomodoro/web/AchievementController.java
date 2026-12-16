package cn.fanqie.pomodoro.web;

import cn.fanqie.pomodoro.dto.ApiDtos.AchievementsResponse;
import cn.fanqie.pomodoro.service.AchievementService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/achievements")
public class AchievementController {
    private final AchievementService achievements;

    public AchievementController(AchievementService achievements) {
        this.achievements = achievements;
    }

    @GetMapping
    public AchievementsResponse current() {
        return achievements.current();
    }
}
