package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.dto.ApiDtos.RegisterRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.SettingsResponse;
import cn.fanqie.pomodoro.web.AuthController;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class SettingsConcurrencyIntegrationTest {
    @Autowired AuthService auth;
    @Autowired SettingsService settings;

    @Test
    void concurrentFirstLoadsForOneStudentBothReturnSettings() throws Exception {
        long userId = auth.register(new RegisterRequest(
                "settings-race-" + UUID.randomUUID(), "password123", "Student")).id();
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> load(userId, ready, start));
            var second = pool.submit(() -> load(userId, ready, start));
            assertThat(ready.await(2, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(first.get(5, TimeUnit.SECONDS).workMinutes()).isEqualTo(25);
            assertThat(second.get(5, TimeUnit.SECONDS).workMinutes()).isEqualTo(25);
        }
    }

    private SettingsResponse load(long userId, CountDownLatch ready, CountDownLatch start) throws Exception {
        var request = new MockHttpServletRequest();
        request.getSession().setAttribute(AuthController.USER_SESSION_KEY, userId);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        ready.countDown();
        start.await();
        try { return settings.getSettings(); }
        finally { RequestContextHolder.resetRequestAttributes(); }
    }
}
