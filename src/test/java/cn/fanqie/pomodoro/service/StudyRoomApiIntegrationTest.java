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
import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StudyRoomApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    MockHttpSession student() throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/auth/register").contentType("application/json")
                .content(json.writeValueAsString(Map.of("username", "chat-" + UUID.randomUUID(), "password", "password123", "nickname", "Student"))))
                .andExpect(status().isCreated()).andReturn().getRequest().getSession();
    }

    @Test
    void privateConversationIsReusableAndOnlyItsMembersCanReadOrSend() throws Exception {
        var alice = student();
        var bob = student();
        var stranger = student();
        String body = json.writeValueAsString(Map.of("userId", bob.getAttribute("fanqie.user")));
        var result = mvc.perform(post("/api/study/conversations").session(alice).contentType("application/json").content(body))
                .andExpect(status().isOk()).andReturn();
        long id = json.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(post("/api/study/conversations").session(bob).contentType("application/json")
                .content(json.writeValueAsString(Map.of("userId", alice.getAttribute("fanqie.user")))))
                .andExpect(jsonPath("$.id").value(id));
        String path = "/api/study/conversations/" + id + "/messages";
        String emoji = "\uD83D\uDC4D\uD83D\uDCAA";
        mvc.perform(post(path).session(alice).contentType("application/json")
                .content(json.writeValueAsString(Map.of("content", emoji, "messageType", "EMOJI"))))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.content").value(emoji));
        mvc.perform(get(path).session(bob)).andExpect(status().isOk()).andExpect(jsonPath("$[0].content").value(emoji));
        mvc.perform(get(path).session(stranger)).andExpect(status().isNotFound());
        mvc.perform(post(path).session(stranger).contentType("application/json").content("{\"content\":\"intrusion\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/study/conversations").session(stranger)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/study/messages").session(stranger)).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(emoji))));
    }

    @Test
    void roomMessagesPersistAndSenderComesFromTheSession() throws Exception {
        var alice = student();
        var bob = student();
        mvc.perform(get("/api/study/room").session(alice)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(1));
        String content = "Study " + UUID.randomUUID();
        mvc.perform(post("/api/study/messages").session(alice).contentType("application/json")
                .content(json.writeValueAsString(Map.of("content", content, "messageType", "TEXT", "senderId", 0))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.senderId").value(alice.getAttribute("fanqie.user")));
        var history = mvc.perform(get("/api/study/messages").session(bob)).andExpect(status().isOk()).andReturn();
        assertThat(history.getResponse().getContentAsString()).contains(content).doesNotContain("passwordHash");
        mvc.perform(post("/api/study/messages").session(alice).contentType("application/json").content("{\"content\":\"  \"}"))
                .andExpect(status().isBadRequest());
    }
}
