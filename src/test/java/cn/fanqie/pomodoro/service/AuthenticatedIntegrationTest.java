package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.dto.ApiDtos.RegisterRequest;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

abstract class AuthenticatedIntegrationTest extends LoggedInTest {
    @Autowired AuthService testAuth;

    @BeforeEach
    void registerTestUser() {
        testUser = testAuth.require(testAuth.register(new RegisterRequest(
                "test-" + UUID.randomUUID(), "password123", "Student")).id());
        loginAs(testUser.getId());
    }
}
