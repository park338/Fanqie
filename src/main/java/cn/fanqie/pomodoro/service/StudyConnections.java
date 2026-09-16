package cn.fanqie.pomodoro.service;

import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

@Component
public class StudyConnections {
    public static final String HTTP_SESSION = "fanqie.httpSession";
    public static final String TAB_ID = "fanqie.tab";
    private final ConcurrentHashMap<String, WebSocketSession> sockets = new ConcurrentHashMap<>();

    public void opened(WebSocketSession socket) { sockets.put(socket.getId(), socket); }
    public void closed(String id) { sockets.remove(id); }

    public boolean active(String id) {
        WebSocketSession socket = id == null ? null : sockets.get(id);
        if (socket == null || !socket.isOpen()) return false;
        return valid((HttpSession) socket.getAttributes().get(HTTP_SESSION),
                (String) socket.getAttributes().get(TAB_ID), socket.getPrincipal().getName());
    }

    public Long userId(String id) {
        WebSocketSession socket = id == null ? null : sockets.get(id);
        if (socket == null || socket.getPrincipal() == null) return null;
        try { return Long.valueOf(socket.getPrincipal().getName()); }
        catch (NumberFormatException ex) { return null; }
    }

    public static boolean valid(HttpSession session, String tab, String userId) {
        try {
            return session != null && userId.equals(String.valueOf(LoginSessions.userId(session, tab)))
                    && (session.getMaxInactiveInterval() <= 0
                        || System.currentTimeMillis() - session.getLastAccessedTime() < session.getMaxInactiveInterval() * 1000L);
        } catch (IllegalStateException ex) { return false; }
    }

    public Set<Long> onlineUserIds() {
        return sockets.values().stream().filter(socket -> active(socket.getId()))
                .map(socket -> Long.valueOf(socket.getPrincipal().getName())).collect(Collectors.toSet());
    }

    public void closeTab(String httpSessionId, String tab) {
        sockets.values().stream().filter(socket -> {
            var session = (HttpSession) socket.getAttributes().get(HTTP_SESSION);
            return session != null && session.getId().equals(httpSessionId)
                    && java.util.Objects.equals(tab, socket.getAttributes().get(TAB_ID));
        }).forEach(this::close);
    }

    @Scheduled(fixedDelay = 15000)
    public void expire() {
        sockets.values().stream().filter(socket -> !active(socket.getId())).forEach(this::close);
    }

    private void close(WebSocketSession socket) {
        try { socket.close(CloseStatus.POLICY_VIOLATION); }
        catch (IOException ignored) { /* A broken connection is already unusable. */ }
        finally { sockets.remove(socket.getId()); }
    }
}
