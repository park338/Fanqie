package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.domain.UserStatus;
import cn.fanqie.pomodoro.dto.ApiDtos.AuthUserDto;
import cn.fanqie.pomodoro.dto.ApiDtos.LoginRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.PasswordUpdateRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.ProfileUpdateRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.RegisterRequest;
import cn.fanqie.pomodoro.entity.UserEntity;
import cn.fanqie.pomodoro.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final Clock clock;

    public AuthService(UserRepository users, PasswordEncoder passwords, Clock clock) {
        this.users = users;
        this.passwords = passwords;
        this.clock = clock;
    }

    @Transactional
    public AuthUserDto register(RegisterRequest request) {
        String username = normalize(request.username());
        String nickname = normalize(request.nickname());
        if (users.existsByUsername(username)) {
            throw new ApiException(HttpStatus.CONFLICT, "用户名已存在");
        }
        LocalDateTime now = now();
        UserEntity user = new UserEntity();
        user.setUsername(username);
        user.setPasswordHash(passwords.encode(request.password()));
        user.setNickname(nickname);
        user.setStatus(UserStatus.ACTIVE);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        return toDto(users.save(user));
    }

    @Transactional(readOnly = true)
    public UserEntity require(Long id) {
        return users.findById(id).filter(user -> user.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "请先登录"));
    }

    @Transactional
    public UserEntity authenticate(LoginRequest request) {
        UserEntity user = users.findByUsername(normalize(request.username())).orElse(null);
        if (user == null || user.getStatus() != UserStatus.ACTIVE || !passwords.matches(request.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "用户名或密码错误");
        }
        LocalDateTime now = now();
        user.setLastLoginAt(now);
        user.setUpdatedAt(now);
        return user;
    }

    @Transactional
    public AuthUserDto updateProfile(UserEntity user, ProfileUpdateRequest request) {
        user = require(UserContext.requireUserId());
        user.setNickname(normalize(request.nickname()));
        user.setUpdatedAt(now());
        return toDto(user);
    }

    @Transactional
    public void updatePassword(UserEntity user, PasswordUpdateRequest request) {
        user = require(UserContext.requireUserId());
        if (!passwords.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "当前密码错误");
        }
        user.setPasswordHash(passwords.encode(request.newPassword()));
        user.setUpdatedAt(now());
    }

    public AuthUserDto toDto(UserEntity user) {
        return new AuthUserDto(user.getId(), user.getUsername(), user.getNickname());
    }

    private String normalize(String value) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "内容不能为空");
        }
        return normalized;
    }

    private LocalDateTime now() { return LocalDateTime.now(clock); }
}
