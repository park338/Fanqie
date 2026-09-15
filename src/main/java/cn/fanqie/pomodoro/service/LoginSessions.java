package cn.fanqie.pomodoro.service;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.UUID;

public final class LoginSessions {
    public static final String TAB_HEADER = "X-Fanqie-Tab";
    public static final String DEFAULT_TAB = "default";
    private static final String USER_KEY = "fanqie.user";

    private LoginSessions() { }

    public static String tab(HttpServletRequest request) {
        String value = request.getHeader(TAB_HEADER);
        // Browser WebSocket handshakes cannot set custom headers.
        if (value == null && request.getRequestURI().equals(request.getContextPath() + "/ws")) {
            value = request.getParameter("tab");
        }
        if (value == null) return DEFAULT_TAB;
        try {
            return UUID.fromString(value).toString().equals(value) ? value : null;
        } catch (IllegalArgumentException ex) { return null; }
    }

    public static Long userId(HttpServletRequest request) {
        return userId(request.getSession(false), tab(request));
    }

    public static Long userId(HttpSession session, String tab) {
        if (session == null || tab == null) return null;
        try {
            Object value = session.getAttribute(key(tab));
            return value instanceof Long id ? id : null;
        } catch (IllegalStateException ex) { return null; }
    }

    public static void login(HttpSession session, String tab, Long userId) {
        session.setAttribute(key(tab), userId);
    }

    public static void logout(HttpSession session, String tab) {
        if (session != null && tab != null) session.removeAttribute(key(tab));
    }

    private static String key(String tab) {
        return DEFAULT_TAB.equals(tab) ? USER_KEY : USER_KEY + "." + tab;
    }
}
