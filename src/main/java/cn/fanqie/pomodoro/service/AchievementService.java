package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.domain.SessionStatus;
import cn.fanqie.pomodoro.domain.TimerMode;
import cn.fanqie.pomodoro.dto.ApiDtos.AchievementDto;
import cn.fanqie.pomodoro.dto.ApiDtos.AchievementsResponse;
import cn.fanqie.pomodoro.entity.AchievementEntity;
import cn.fanqie.pomodoro.entity.TimerSessionEntity;
import cn.fanqie.pomodoro.entity.UserEntity;
import cn.fanqie.pomodoro.repository.AchievementRepository;
import cn.fanqie.pomodoro.repository.AgentPlanDraftRepository;
import cn.fanqie.pomodoro.repository.ChatMessageRepository;
import cn.fanqie.pomodoro.repository.PrivateMessageRepository;
import cn.fanqie.pomodoro.repository.TimerSessionRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Computes the user's streak and evaluates the ten achievement rules.
 * Rules are re-evaluated on every read; a newly satisfied condition is persisted
 * once (unique user_id + code) so the unlock time never changes afterwards.
 */
@Service
public class AchievementService {
    private final AchievementRepository achievements;
    private final TimerSessionRepository timerSessions;
    private final AgentPlanDraftRepository planDrafts;
    private final ChatMessageRepository roomMessages;
    private final PrivateMessageRepository privateMessages;
    private final AuthService auth;
    private final Clock clock;

    public AchievementService(
            AchievementRepository achievements,
            TimerSessionRepository timerSessions,
            AgentPlanDraftRepository planDrafts,
            ChatMessageRepository roomMessages,
            PrivateMessageRepository privateMessages,
            AuthService auth,
            Clock clock
    ) {
        this.achievements = achievements;
        this.timerSessions = timerSessions;
        this.planDrafts = planDrafts;
        this.roomMessages = roomMessages;
        this.privateMessages = privateMessages;
        this.auth = auth;
        this.clock = clock;
    }

    @Transactional
    public AchievementsResponse current() {
        Long userId = UserContext.requireUserId();
        return evaluate(userId, true);
    }

    @Transactional
    public AchievementsResponse evaluate(Long userId, boolean persist) {
        List<TimerSessionEntity> completed = timerSessions.findByUserIdAndModeAndStatusOrderByStartedAtAsc(
                userId, TimerMode.POMODORO, SessionStatus.COMPLETED);
        long total = completed.size();
        Map<LocalDate, Integer> perDay = new HashMap<>();
        boolean earlyBird = false;
        for (TimerSessionEntity session : completed) {
            LocalDate date = session.getStartedAt().toLocalDate();
            perDay.merge(date, 1, Integer::sum);
            if (session.getStartedAt().getHour() < 7) {
                earlyBird = true;
            }
        }
        int currentStreak = currentStreak(perDay, LocalDate.now(clock));
        int longestStreak = longestStreak(perDay);
        int bestDay = perDay.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        boolean hasPlan = planDrafts.existsByUserId(userId);
        boolean hasStudyMessage = roomMessages.existsBySenderId(userId) || privateMessages.existsBySenderId(userId);

        List<Rule> rules = List.of(
                new Rule("FIRST_POMODORO", "第一颗番茄", "完成第 1 个番茄", "focus", (int) Math.min(total, 1), 1),
                new Rule("STREAK_3", "三日连胜", "连续 3 天完成番茄", "streak", Math.min(currentStreak, 3), 3),
                new Rule("STREAK_7", "一周不断", "连续 7 天完成番茄", "streak", Math.min(currentStreak, 7), 7),
                new Rule("STREAK_30", "月度恒心", "连续 30 天完成番茄", "streak", Math.min(currentStreak, 30), 30),
                new Rule("DAILY_8", "高产一天", "单日完成 8 个番茄", "focus", Math.min(bestDay, 8), 8),
                new Rule("TOTAL_50", "五十颗番茄", "累计完成 50 个番茄", "focus", (int) Math.min(total, 50), 50),
                new Rule("TOTAL_200", "两百颗番茄", "累计完成 200 个番茄", "focus", (int) Math.min(total, 200), 200),
                new Rule("EARLY_BIRD", "早起鸟", "在早上 7 点前开始并完成一个番茄", "habit", earlyBird ? 1 : 0, 1),
                new Rule("FIRST_AI_PLAN", "首份计划", "第一次让时间管理大师生成计划", "ai", hasPlan ? 1 : 0, 1),
                new Rule("FIRST_STUDY_MESSAGE", "自习室初聊", "在自习室发出第一条消息", "social", hasStudyMessage ? 1 : 0, 1)
        );

        Map<String, AchievementEntity> unlocked = new HashMap<>();
        for (AchievementEntity entity : achievements.findByUserId(userId)) {
            unlocked.put(entity.getCode(), entity);
        }
        List<AchievementDto> items = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now(clock);
        for (Rule rule : rules) {
            AchievementEntity entity = unlocked.get(rule.code());
            boolean satisfied = rule.progress() >= rule.target();
            if (satisfied && entity == null) {
                if (persist) {
                    UserEntity user = auth.require(userId);
                    entity = achievements.save(new AchievementEntity(user, rule.code(), now));
                } else {
                    entity = new AchievementEntity(null, rule.code(), now);
                }
            }
            items.add(new AchievementDto(
                    rule.code(),
                    rule.title(),
                    rule.description(),
                    rule.category(),
                    entity != null,
                    entity == null ? null : entity.getUnlockedAt(),
                    rule.progress(),
                    rule.target()
            ));
        }
        items.sort(Comparator.comparing((AchievementDto item) -> !item.unlocked())
                .thenComparingInt(item -> switch (item.category()) {
                    case "focus" -> 0;
                    case "streak" -> 1;
                    case "habit" -> 2;
                    case "ai" -> 3;
                    default -> 4;
                }));
        return new AchievementsResponse(currentStreak, longestStreak, total, items);
    }

    private int currentStreak(Map<LocalDate, Integer> perDay, LocalDate today) {
        LocalDate cursor = today;
        if (!perDay.containsKey(cursor)) {
            cursor = cursor.minusDays(1);
        }
        int streak = 0;
        while (perDay.containsKey(cursor)) {
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }

    private int longestStreak(Map<LocalDate, Integer> perDay) {
        int best = 0;
        for (LocalDate day : perDay.keySet()) {
            if (perDay.containsKey(day.minusDays(1))) {
                continue;
            }
            int length = 0;
            LocalDate cursor = day;
            while (perDay.containsKey(cursor)) {
                length++;
                cursor = cursor.plusDays(1);
            }
            best = Math.max(best, length);
        }
        return best;
    }

    private record Rule(String code, String title, String description, String category, int progress, int target) {
    }
}
