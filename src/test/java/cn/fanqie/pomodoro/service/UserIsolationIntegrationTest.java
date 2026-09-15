package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.dto.ApiDtos.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class UserIsolationIntegrationTest extends AuthenticatedIntegrationTest {
    @Autowired SettingsService settings;
    @Autowired TimerService timer;
    @Autowired TaskService tasks;
    @Autowired StatsService stats;
    @Autowired ScheduleService schedule;
    @Autowired InterruptionService interruptions;
    @Autowired AgentService agent;

    @Test
    void schedulesInterruptionsAndConflictsArePrivateToTheirOwner() {
        var alice = testUser;
        var start = java.time.LocalDateTime.now().plusDays(1).withHour(9).withMinute(0);
        var item = schedule.create(new ScheduleUpsertRequest("Alice", start, start.plusMinutes(25), null, null, null, null));
        interruptions.record(new CreateInterruptionRequest("Alice note", null));
        registerTestUser();
        assertThat(schedule.findByIds(java.util.List.of(item.id()))).isEmpty();
        assertThat(interruptions.today()).isEmpty();
        assertThatThrownBy(() -> schedule.delete(item.id())).isInstanceOf(ApiException.class);
        schedule.create(new ScheduleUpsertRequest("Bob", start, start.plusMinutes(25), null, null, null, null));
        loginAs(alice.getId());
        assertThat(schedule.upcoming(2)).extracting(ScheduleItemDto::title).containsExactly("Alice");
        assertThat(interruptions.today()).extracting(InterruptionDto::note).containsExactly("Alice note");
    }

    @Test
    void directServiceCallsAlsoRequireLoginEvenForEmptyOrMissingResources() {
        clearSession();
        for (Runnable call : java.util.List.<Runnable>of(tasks::list, settings::getSettings, timer::current,
                schedule::today, stats::today, interruptions::today, agent::recentPlans,
                () -> tasks.delete(-1L), () -> schedule.delete(-1L),
                () -> schedule.findByIds(java.util.List.of()), () -> agent.previewPlan(-1L),
                () -> agent.timeMaster(null))) {
            assertThatThrownBy(call::run).isInstanceOf(ApiException.class)
                    .satisfies(error -> assertThat(((ApiException) error).getStatus().value()).isEqualTo(401));
        }
    }

    @Test
    void eachStudentHasIndependentSettingsTasksAndTimer() {
        var alice = testUser;
        settings.update(new SettingsUpdateRequest(40, 5, 15, 4, false, "soft-bell", false, 50, "system"));
        var task = tasks.create(new CreateTaskRequest("Alice homework", 2));
        var started = timer.start(null);
        registerTestUser();
        assertThat(settings.getSettings().workMinutes()).isEqualTo(25);
        assertThat(tasks.list()).isEmpty();
        assertThat(timer.current().sessionId()).isNull();
        assertThat(stats.today().sessionsToday()).isZero();
        assertThatThrownBy(() -> tasks.setActive(task.id())).isInstanceOf(ApiException.class);
        loginAs(alice.getId());
        assertThat(settings.getSettings().workMinutes()).isEqualTo(40);
        assertThat(timer.current().sessionId()).isEqualTo(started.sessionId());
    }
}
