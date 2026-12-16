package cn.fanqie.pomodoro.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @Test
    void twoTabsKeepTheirOwnAccountsAndLogoutOnlyAffectsTheCurrentTab() throws Exception {
        var browser = new MockHttpSession();
        String tabA = UUID.randomUUID().toString();
        String tabB = UUID.randomUUID().toString();
        String alice = "alice-" + UUID.randomUUID();
        String bob = "bob-" + UUID.randomUUID();
        for (var entry : Map.of(tabA, alice, tabB, bob).entrySet()) {
            mvc.perform(post("/api/auth/register").session(browser).header("X-Fanqie-Tab", entry.getKey())
                    .contentType("application/json").content(json.writeValueAsString(Map.of(
                            "username", entry.getValue(), "password", "password123", "nickname", entry.getValue()))))
                    .andExpect(status().isCreated());
        }
        mvc.perform(get("/api/auth/me").session(browser).header("X-Fanqie-Tab", tabA))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value(alice));
        mvc.perform(get("/api/auth/me").session(browser).header("X-Fanqie-Tab", tabB))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value(bob));
        mvc.perform(post("/api/tasks").session(browser).header("X-Fanqie-Tab", tabA).contentType("application/json")
                .content("{\"title\":\"Alice homework\",\"estimatedPomodoros\":2,\"priority\":2}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/timer/start").session(browser).header("X-Fanqie-Tab", tabA)
                .contentType("application/json").content("{}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/tasks").session(browser).header("X-Fanqie-Tab", tabB))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/timer").session(browser).header("X-Fanqie-Tab", tabB))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sessionId").isEmpty());
        mvc.perform(get("/api/tasks").session(browser).header("X-Fanqie-Tab", tabA))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].title").value("Alice homework"));
        mvc.perform(get("/api/timer").session(browser).header("X-Fanqie-Tab", tabA))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sessionId").isNumber());
        mvc.perform(post("/api/auth/logout").session(browser).header("X-Fanqie-Tab", tabA))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/tasks").session(browser).header("X-Fanqie-Tab", tabA))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").session(browser).header("X-Fanqie-Tab", tabB))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value(bob));
        mvc.perform(get("/api/tasks").session(browser).header("X-Fanqie-Tab", UUID.randomUUID().toString()))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/tasks").session(browser)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/tasks").session(browser).header("X-Fanqie-Tab", "invalid"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").session(browser).header("X-Fanqie-Tab", tabA)
                .contentType("application/json").content(json.writeValueAsString(Map.of("username", alice, "password", "wrongpass"))))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").session(browser).header("X-Fanqie-Tab", tabB))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value(bob));
        mvc.perform(post("/api/auth/login").session(browser).header("X-Fanqie-Tab", tabA)
                .contentType("application/json").content(json.writeValueAsString(Map.of("username", alice, "password", "password123"))))
                .andExpect(status().isOk());
        mvc.perform(get("/api/tasks").session(browser).header("X-Fanqie-Tab", tabA))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].title").value("Alice homework"));
    }

    @Test
    void healthEndpointIsPublicForContainerProbes() throws Exception {
        mvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void anonymousRequestsCannotReachAnyBusinessApi() throws Exception {
        for (String path : new String[]{"/api/tasks", "/api/settings", "/api/timer", "/api/schedule/today",
                "/api/stats/today", "/api/interruptions/today", "/api/agent/plans", "/api/study/room", "/ws"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/agent/time-master").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void accountChangesPersistAcrossLoginAndLogoutInvalidatesAccess() throws Exception {
        String username = "api-" + UUID.randomUUID();
        var result = mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsString(
                Map.of("username", username, "password", "password123", "nickname", "Student"))))
                .andExpect(status().isCreated()).andReturn();
        var session = (MockHttpSession) result.getRequest().getSession(false);
        mvc.perform(get("/api/tasks").session(session)).andExpect(status().isOk());
        mvc.perform(patch("/api/auth/profile").session(session).contentType("application/json").content("{\"nickname\":\"New name\"}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/auth/password").session(session).contentType("application/json")
                .content("{\"currentPassword\":\"password123\",\"newPassword\":\"newpassword123\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/logout").session(session)).andExpect(status().isNoContent());
        mvc.perform(get("/api/tasks")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType("application/json").content(json.writeValueAsString(
                Map.of("username", username, "password", "newpassword123"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nickname").value("New name"));
    }
}
