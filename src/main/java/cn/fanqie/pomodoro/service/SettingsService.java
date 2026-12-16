package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.dto.ApiDtos.SettingsResponse;
import cn.fanqie.pomodoro.dto.ApiDtos.SettingsUpdateRequest;
import cn.fanqie.pomodoro.entity.SettingEntity;
import cn.fanqie.pomodoro.repository.SettingRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SettingsService {
    private final SettingRepository settings;
    private final Clock clock;
    private final AuthService auth;

    public SettingsService(SettingRepository settings, Clock clock, AuthService auth) {
        this.settings = settings;
        this.clock = clock;
        this.auth = auth;
    }

    @Transactional
    public SettingsResponse getSettings() {
        return toDto(getOrCreate());
    }

    @Transactional
    public SettingEntity getOrCreate() {
        Long userId = UserContext.requireUserId();
        var existing = settings.findByUserId(userId);
        if (existing.isPresent()) return existing.get();
        auth.require(userId);
        settings.insertDefaultsIfAbsent(userId, now());
        // A locking read sees a concurrent insert even under MySQL REPEATABLE READ.
        return settings.findInitializedByUserId(userId)
                .orElseThrow(() -> new IllegalStateException("无法初始化用户设置"));
    }

    /** Read-only lookup used by the sweeper, which runs without a request context. */
    @Transactional(readOnly = true)
    public java.util.Optional<SettingEntity> find(Long userId) {
        return settings.findByUserId(userId);
    }

    @Transactional
    public SettingsResponse update(SettingsUpdateRequest request) {
        SettingEntity entity = getOrCreate();
        entity.setWorkMinutes(request.workMinutes());
        entity.setShortBreakMinutes(request.shortBreakMinutes());        entity.setLongBreakMinutes(request.longBreakMinutes());
        entity.setLongBreakInterval(request.longBreakInterval());
        entity.setNotificationsEnabled(request.notificationsEnabled());
        entity.setAlarmSound(request.alarmSound().trim());
        entity.setAlarmRepeat(request.alarmRepeat());
        entity.setAlarmVolume(request.alarmVolume());
        entity.setTheme(request.theme().trim());
        entity.setOvertimeEnabled(request.overtimeEnabled());
        entity.setAutoStartNext(request.autoStartNext());
        entity.touch(now());
        return toDto(entity);
    }

    public int durationSeconds(SettingEntity settings, cn.fanqie.pomodoro.domain.TimerMode mode) {
        return switch (mode) {
            case POMODORO -> settings.getWorkMinutes() * 60;
            case SHORT_BREAK -> settings.getShortBreakMinutes() * 60;
            case LONG_BREAK -> settings.getLongBreakMinutes() * 60;
        };
    }

    private SettingsResponse toDto(SettingEntity entity) {
        return new SettingsResponse(
                entity.getWorkMinutes(),
                entity.getShortBreakMinutes(),
                entity.getLongBreakMinutes(),
                entity.getLongBreakInterval(),
                entity.isNotificationsEnabled(),
                entity.getAlarmSound(),
                entity.isAlarmRepeat(),
                entity.getAlarmVolume(),
                entity.getTheme(),
                entity.isOvertimeEnabled(),
                entity.isAutoStartNext()
        );
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
