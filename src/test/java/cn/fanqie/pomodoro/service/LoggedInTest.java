package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.entity.UserEntity;
import cn.fanqie.pomodoro.web.AuthController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

abstract class LoggedInTest {
    protected UserEntity testUser;

    @BeforeEach
    void establishSession() {
        testUser = new UserEntity();
        ReflectionTestUtils.setField(testUser, "id", 1L);
        loginAs(1L);
    }

    protected void loginAs(Long id) {
        var request = new MockHttpServletRequest();
        request.getSession().setAttribute(AuthController.USER_SESSION_KEY, id);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void clearSession() {
        RequestContextHolder.resetRequestAttributes();
    }
}
