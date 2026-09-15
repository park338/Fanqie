package cn.fanqie.pomodoro.service;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

public final class UserContext {
    private UserContext() { }

    public static Long requireUserId() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "请先登录");
        HttpServletRequest request = attributes.getRequest();
        return cn.fanqie.pomodoro.web.AuthController.currentUserId(request);
    }

}
