package cn.fanqie.pomodoro.web;

import cn.fanqie.pomodoro.dto.ApiDtos.AuthUserDto;
import cn.fanqie.pomodoro.dto.ApiDtos.LoginRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.PasswordUpdateRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.ProfileUpdateRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.RegisterRequest;
import cn.fanqie.pomodoro.entity.UserEntity;
import cn.fanqie.pomodoro.service.AuthService;
import cn.fanqie.pomodoro.service.LoginSessions;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    public static final String USER_SESSION_KEY = "fanqie.user";
    private final AuthService auth;
    private final cn.fanqie.pomodoro.service.StudyConnections connections;

    public AuthController(AuthService auth, cn.fanqie.pomodoro.service.StudyConnections connections) {
        this.auth = auth;
        this.connections = connections;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthUserDto register(@Valid @RequestBody RegisterRequest request, HttpServletRequest servletRequest) {
        AuthUserDto registered = auth.register(request);
        UserEntity user = auth.require(registered.id());
        establishSession(servletRequest, user);
        return auth.toDto(user);
    }

    @PostMapping("/login")
    public AuthUserDto login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
        UserEntity user = auth.authenticate(request);
        establishSession(servletRequest, user);
        return auth.toDto(user);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            String tab = LoginSessions.tab(request);
            LoginSessions.logout(session, tab);
            connections.closeTab(session.getId(), tab);
        }
    }

    @GetMapping("/me")
    public AuthUserDto me(HttpServletRequest request) {
        return auth.toDto(currentUser(request));
    }

    @PatchMapping("/profile")
    public AuthUserDto profile(@Valid @RequestBody ProfileUpdateRequest update, HttpServletRequest request) {
        return auth.updateProfile(currentUser(request), update);
    }

    @PatchMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void password(@Valid @RequestBody PasswordUpdateRequest update, HttpServletRequest request) {
        auth.updatePassword(currentUser(request), update);
    }

    public static Long currentUserId(HttpServletRequest request) {
        Long id = LoginSessions.userId(request);
        if (id == null) {
            throw new cn.fanqie.pomodoro.service.ApiException(HttpStatus.UNAUTHORIZED, "请先登录");
        }
        return id;
    }

    private void establishSession(HttpServletRequest request, UserEntity user) {
        String tab = LoginSessions.tab(request);
        if (tab == null) throw new cn.fanqie.pomodoro.service.ApiException(HttpStatus.BAD_REQUEST, "无效的页面标识");
        if (request.getSession(false) != null) connections.closeTab(request.getSession().getId(), tab);
        request.getSession(true);
        request.changeSessionId();
        LoginSessions.login(request.getSession(), tab, user.getId());
    }

    private UserEntity currentUser(HttpServletRequest request) {
        return authUser(currentUserId(request));
    }

    private UserEntity authUser(Long id) {
        return auth.require(id);
    }
}
