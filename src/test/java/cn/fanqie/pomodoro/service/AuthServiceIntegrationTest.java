package cn.fanqie.pomodoro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cn.fanqie.pomodoro.dto.ApiDtos.LoginRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.RegisterRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.AuthUserDto;
import cn.fanqie.pomodoro.repository.UserRepository;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class AuthServiceIntegrationTest {
    @Autowired AuthService auth;
    @Autowired UserRepository users;

    private String username() { return "student-" + UUID.randomUUID(); }

    @Test
    void registersUserWithEncodedPasswordAndAuthenticates() {
        String username = username();
        AuthUserDto registered = auth.register(new RegisterRequest(username, "password123", "小明"));
        var authenticated = auth.authenticate(new LoginRequest(username, "password123"));

        assertThat(registered.username()).isEqualTo(username);
        assertThat(authenticated.getNickname()).isEqualTo("小明");
        assertThat(authenticated.getPasswordHash()).isNotEqualTo("password123");
    }

    @Test
    void rejectsDuplicateAndIncorrectCredentials() {
        String username = username();
        auth.register(new RegisterRequest(username, "password123", "小明"));

        assertThatThrownBy(() -> auth.register(new RegisterRequest(username, "password456", "小红")))
                .isInstanceOf(ApiException.class)
                .hasMessage("用户名已存在");
        assertThatThrownBy(() -> auth.authenticate(new LoginRequest(username, "wrongpass")))
                .isInstanceOf(ApiException.class)
                .hasMessage("用户名或密码错误");
    }
}
