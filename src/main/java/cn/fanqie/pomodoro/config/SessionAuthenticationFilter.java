package cn.fanqie.pomodoro.config;

import cn.fanqie.pomodoro.service.ApiException;
import cn.fanqie.pomodoro.service.AuthService;
import cn.fanqie.pomodoro.service.LoginSessions;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

final class SessionAuthenticationFilter extends OncePerRequestFilter {
    private final AuthService auth;

    SessionAuthenticationFilter(AuthService auth) { this.auth = auth; }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // Session cookies are only accepted from the same origin for browser writes.
        if (!List.of("GET", "HEAD", "OPTIONS").contains(request.getMethod()) && !sameOrigin(request)) {
            response.sendError(403);
            return;
        }
        var session = request.getSession(false);
        Long userId = LoginSessions.userId(request);
        if (userId != null) {
            try {
                auth.require(userId);
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of()));
                SecurityContextHolder.setContext(context);
            } catch (ApiException ex) {
                LoginSessions.logout(session, LoginSessions.tab(request));
            }
        }
        chain.doFilter(request, response);
    }

    private boolean sameOrigin(HttpServletRequest request) {
        if ("cross-site".equals(request.getHeader("Sec-Fetch-Site"))) return false;
        String origin = request.getHeader("Origin");
        if (origin == null) return true;
        try {
            URI uri = URI.create(origin);
            if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))) return false;
            if (uri.getRawAuthority().equalsIgnoreCase(request.getHeader("Host"))) return true;
            String host = uri.getHost();
            return ("127.0.0.1".equals(host) || "localhost".equalsIgnoreCase(host))
                    && (uri.getPort() == 5173 || uri.getPort() == 5174);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
