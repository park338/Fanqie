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
import static org.hamcrest.Matchers.hasItem;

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

    @Test
    void studentCanCreateRoomAndFindItInTheRoomList() throws Exception {
        var alice = student();
        String name = "高数晚自习-" + UUID.randomUUID();

        mvc.perform(post("/api/study/rooms").session(alice).contentType("application/json")
                .content(json.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value(name))
                .andExpect(jsonPath("$.joined").value(true));

        mvc.perform(get("/api/study/rooms").session(alice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", hasItem(name)));
    }

    @Test
    void anotherStudentCanJoinACreatedRoomAndSeeJoinedState() throws Exception {
        var alice = student();
        var bob = student();
        String name = "英语阅读-" + UUID.randomUUID();
        var created = mvc.perform(post("/api/study/rooms").session(alice).contentType("application/json")
                        .content(json.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isCreated())
                .andReturn();
        long roomId = json.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(get("/api/study/rooms").session(bob))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + roomId + ")].joined").value(false));

        mvc.perform(post("/api/study/rooms/" + roomId + "/join").session(bob))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(roomId))
                .andExpect(jsonPath("$.joined").value(true))
                .andExpect(jsonPath("$.memberCount").value(2));
    }

    @Test
    void studentCanLeaveRoomWithoutDeletingIt() throws Exception {
        var alice = student();
        String name = "物理讨论-" + UUID.randomUUID();
        var created = mvc.perform(post("/api/study/rooms").session(alice).contentType("application/json")
                        .content(json.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isCreated())
                .andReturn();
        long roomId = json.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(delete("/api/study/rooms/" + roomId + "/join").session(alice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(roomId))
                .andExpect(jsonPath("$.joined").value(false))
                .andExpect(jsonPath("$.memberCount").value(0));

        mvc.perform(get("/api/study/rooms").session(alice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + roomId + ")].joined").value(false))
                .andExpect(jsonPath("$[?(@.id == " + roomId + ")].name").value(name));
    }

    @Test
    void roomCreatorCanDisableAndEnableTheirRoom() throws Exception {
        var alice = student();
        var bob = student();
        String name = "暂时停用-" + UUID.randomUUID();
        var created = mvc.perform(post("/api/study/rooms").session(alice).contentType("application/json")
                        .content(json.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isCreated())
                .andReturn();
        long roomId = json.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        String path = "/api/study/rooms/" + roomId;

        mvc.perform(post(path + "/disable").session(bob)).andExpect(status().isForbidden());
        mvc.perform(post(path + "/disable").session(alice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disabled").value(true))
                .andExpect(jsonPath("$.manageable").value(true));
        mvc.perform(post(path + "/join").session(bob)).andExpect(status().isForbidden());
        mvc.perform(get(path + "/messages").session(alice)).andExpect(status().isForbidden());
        mvc.perform(get(path + "/online").session(alice)).andExpect(status().isForbidden());
        mvc.perform(post(path + "/enable").session(bob)).andExpect(status().isForbidden());
        mvc.perform(post(path + "/enable").session(alice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disabled").value(false));
        mvc.perform(post(path + "/join").session(bob)).andExpect(status().isOk());
    }

    @Test
    void onlyRoomCreatorCanDeleteTheirRoom() throws Exception {
        var alice = student();
        var bob = student();
        String name = "待删除房间-" + UUID.randomUUID();
        var created = mvc.perform(post("/api/study/rooms").session(alice).contentType("application/json")
                        .content(json.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isCreated())
                .andReturn();
        long roomId = json.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        String path = "/api/study/rooms/" + roomId;

        mvc.perform(delete(path).session(bob)).andExpect(status().isForbidden());
        mvc.perform(delete(path).session(alice)).andExpect(status().isNoContent());
        mvc.perform(get(path).session(alice)).andExpect(status().isNotFound());
        mvc.perform(get("/api/study/rooms").session(bob))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(name))));
    }

    @Test
    void roomMessagesAreVisibleAndWritableOnlyAfterJoiningThatRoom() throws Exception {
        var alice = student();
        var bob = student();
        var stranger = student();
        String name = "线性代数-" + UUID.randomUUID();
        var created = mvc.perform(post("/api/study/rooms").session(alice).contentType("application/json")
                        .content(json.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isCreated())
                .andReturn();
        long roomId = json.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        String messagesPath = "/api/study/rooms/" + roomId + "/messages";
        String content = "只属于这个房间-" + UUID.randomUUID();

        mvc.perform(get(messagesPath).session(bob)).andExpect(status().isForbidden());
        mvc.perform(post(messagesPath).session(bob).contentType("application/json")
                        .content(json.writeValueAsString(Map.of("content", content))))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/study/rooms/" + roomId + "/join").session(bob))
                .andExpect(status().isOk());
        mvc.perform(post(messagesPath).session(alice).contentType("application/json")
                        .content(json.writeValueAsString(Map.of("content", content, "messageType", "TEXT"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.senderId").value(alice.getAttribute("fanqie.user")));
        mvc.perform(get(messagesPath).session(bob))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].content", hasItem(content)));
        mvc.perform(get(messagesPath).session(stranger)).andExpect(status().isForbidden());
        mvc.perform(get("/api/study/messages").session(bob))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(content))));
    }
}
