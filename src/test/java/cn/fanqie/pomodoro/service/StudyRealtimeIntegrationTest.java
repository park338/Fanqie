package cn.fanqie.pomodoro.service;

import java.lang.reflect.Type;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpSessionEvent;
import jakarta.servlet.http.HttpSessionListener;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.web.servlet.ServletListenerRegistrationBean;
import org.springframework.context.event.EventListener;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.*;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;
import java.time.Duration;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class StudyRealtimeIntegrationTest {
    @LocalServerPort int port;
    @Autowired TestRestTemplate http;
    @Autowired Subscriptions subscriptions;
    @Autowired Sessions sessions;
    @Autowired StudyConnections connections;

    @Test
    void tabsSharingACookieKeepTheirSocketsAndPrivateMessageIdentities() throws Exception {
        subscriptions.events.clear();
        var alice = registerTab(new HttpHeaders(), UUID.randomUUID().toString());
        try (var aliceSocket = new RealtimeClient(alice)) {
            var bob = registerTab(alice, UUID.randomUUID().toString());
            // Browsers apply the rotated cookie to all tabs, including Alice's requests.
            alice.set(HttpHeaders.COOKIE, bob.getFirst(HttpHeaders.COOKIE));
            try (var bobSocket = new RealtimeClient(bob)) {
                var aliceUser = http.exchange("/api/auth/me", HttpMethod.GET, new HttpEntity<>(alice), Map.class).getBody();
                var bobUser = http.exchange("/api/auth/me", HttpMethod.GET, new HttpEntity<>(bob), Map.class).getBody();
                assertThat(aliceUser.get("id")).isNotEqualTo(bobUser.get("id"));
                var conversation = http.exchange("/api/study/conversations", HttpMethod.POST,
                        new HttpEntity<>(Map.of("userId", bobUser.get("id")), alice), Map.class);
                assertThat(conversation.getStatusCode()).isEqualTo(HttpStatus.OK);
                String content = "Private " + UUID.randomUUID();
                var sent = http.exchange("/api/study/conversations/" + conversation.getBody().get("id") + "/messages", HttpMethod.POST,
                        new HttpEntity<>(Map.of("content", content), alice), Map.class);
                assertThat(sent.getStatusCode()).isEqualTo(HttpStatus.CREATED);
                for (var socket : new RealtimeClient[]{aliceSocket, bobSocket}) {
                    var message = socket.messages.poll(3, TimeUnit.SECONDS);
                    assertThat(message).isNotNull();
                    assertThat(message.get("content")).isEqualTo(content);
                    assertThat(message.get("senderId")).isEqualTo(aliceUser.get("id"));
                }
                http.exchange("/api/auth/logout", HttpMethod.POST, new HttpEntity<>(alice), String.class);
                assertThat(aliceSocket.closed.await(3, TimeUnit.SECONDS)).isTrue();
                assertThat(http.exchange("/api/tasks", HttpMethod.GET, new HttpEntity<>(alice), String.class).getStatusCode())
                        .isEqualTo(HttpStatus.UNAUTHORIZED);
                var publicMessage = http.exchange("/api/study/messages", HttpMethod.POST,
                        new HttpEntity<>(Map.of("content", content), bob), String.class);
                assertThat(publicMessage.getStatusCode()).isEqualTo(HttpStatus.CREATED);
                assertThat(bobSocket.messages.poll(3, TimeUnit.SECONDS)).isNotNull();
                assertThat(bobSocket.closed.getCount()).isEqualTo(1);
                var unknownTab = new HttpHeaders();
                unknownTab.addAll(bob);
                unknownTab.set(LoginSessions.TAB_HEADER, UUID.randomUUID().toString());
                assertThatThrownBy(() -> new RealtimeClient(unknownTab)).isInstanceOf(ExecutionException.class);
                var noCookie = new HttpHeaders();
                noCookie.set(LoginSessions.TAB_HEADER, bob.getFirst(LoginSessions.TAB_HEADER));
                assertThat(http.exchange("/api/auth/me", HttpMethod.GET, new HttpEntity<>(noCookie), String.class).getStatusCode())
                        .isEqualTo(HttpStatus.UNAUTHORIZED);
            }
        }
    }

    @Test
    void requestsExtendTheSessionButIdleExpiryRejectsHttpAndClosesChat() throws Exception {
        sessions.created.clear();
        subscriptions.events.clear();
        var headers = registerTab(new HttpHeaders(), UUID.randomUUID().toString());
        var session = sessions.created.poll(2, TimeUnit.SECONDS);
        assertThat(session).isNotNull();
        try (var socket = new RealtimeClient(headers)) {
            session.setMaxInactiveInterval(2);
            long started = System.nanoTime();
            await().pollInterval(Duration.ofMillis(200)).atMost(Duration.ofSeconds(5)).until(() -> {
                assertThat(http.exchange("/api/auth/me", HttpMethod.GET, new HttpEntity<>(headers), String.class).getStatusCode())
                        .isEqualTo(HttpStatus.OK);
                return System.nanoTime() - started > Duration.ofSeconds(3).toNanos();
            });
            assertThat(socket.closed.getCount()).isEqualTo(1);
            await().pollInterval(Duration.ofMillis(100)).atMost(Duration.ofSeconds(4)).until(() ->
                    !StudyConnections.valid(session, headers.getFirst(LoginSessions.TAB_HEADER),
                            String.valueOf(LoginSessions.userId(session, headers.getFirst(LoginSessions.TAB_HEADER)))));
            assertThat(http.exchange("/api/auth/me", HttpMethod.GET, new HttpEntity<>(headers), String.class).getStatusCode())
                    .isEqualTo(HttpStatus.UNAUTHORIZED);
            connections.expire();
            assertThat(socket.closed.await(3, TimeUnit.SECONDS)).isTrue();
        }
    }

    HttpHeaders registerTab(HttpHeaders previous, String tab) {
        var headers = new HttpHeaders();
        headers.addAll(previous);
        headers.set(LoginSessions.TAB_HEADER, tab);
        var response = http.exchange("/api/auth/register", HttpMethod.POST, new HttpEntity<>(Map.of(
                "username", "tabs-" + UUID.randomUUID(), "password", "password123", "nickname", "Student"), headers), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        headers.set(HttpHeaders.COOKIE, response.getHeaders().getFirst(HttpHeaders.SET_COOKIE).split(";")[0]);
        return headers;
    }

    class RealtimeClient implements AutoCloseable {
        final WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        final BlockingQueue<Map<?, ?>> messages = new LinkedBlockingQueue<>();
        final BlockingQueue<Throwable> errors = new LinkedBlockingQueue<>();
        final CountDownLatch closed = new CountDownLatch(1);

        RealtimeClient(HttpHeaders restHeaders) throws Exception {
            this(restHeaders, "/user/queue/private-messages", "/topic/rooms/1/messages");
        }

        RealtimeClient(HttpHeaders restHeaders, String... destinations) throws Exception {
            client.setMessageConverter(new MappingJackson2MessageConverter());
            var headers = new WebSocketHttpHeaders();
            if (restHeaders.containsKey(HttpHeaders.COOKIE)) headers.set(HttpHeaders.COOKIE, restHeaders.getFirst(HttpHeaders.COOKIE));
            try {
                var socket = client.connectAsync("ws://127.0.0.1:" + port + "/ws?tab=" + restHeaders.getFirst(LoginSessions.TAB_HEADER),
                        headers, new StompSessionHandlerAdapter() {
                            @Override public void handleTransportError(StompSession session, Throwable exception) {
                                errors.add(exception);
                                closed.countDown();
                            }
                            @Override public void handleException(StompSession session, StompCommand command,
                                    StompHeaders headers, byte[] payload, Throwable exception) {
                                errors.add(exception);
                            }
                        }).get(5, TimeUnit.SECONDS);
                session = socket;
                for (String destination : destinations) subscribe(destination);
            } catch (Exception | AssertionError ex) { client.stop(); throw ex; }
        }

        StompSession session;

        void subscribe(String destination) throws InterruptedException {
            session.subscribe(destination, new StompFrameHandler() {
                @Override public Type getPayloadType(StompHeaders headers) { return Map.class; }
                @Override public void handleFrame(StompHeaders headers, Object payload) { messages.add((Map<?, ?>) payload); }
            });
            if (destination.equals("/user/queue/private-messages") || destination.equals("/topic/rooms/1/messages")) {
                assertThat(subscriptions.events.poll(3, TimeUnit.SECONDS)).isNotNull();
            }
        }

        @Override public void close() { client.stop(); }
    }

    @Test
    void loginAllowsTwelveHoursOfInactivityByDefault() throws Exception {
        sessions.created.clear();
        var headers = register();
        var session = sessions.created.poll(2, TimeUnit.SECONDS);
        assertThat(session).isNotNull();
        assertThat(session.getMaxInactiveInterval()).isEqualTo(12 * 60 * 60);
        http.exchange("/api/auth/logout", HttpMethod.POST, new HttpEntity<>(headers), String.class);
    }

    @Test
    void subscribedStudentsReceiveCommittedMessagesAndLogoutClosesTheSocket() throws Exception {
        var headers = register();
        var restHeaders = new HttpHeaders();
        restHeaders.add(HttpHeaders.COOKIE, headers.getFirst(HttpHeaders.COOKIE));
        var client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new MappingJackson2MessageConverter());
        var received = new LinkedBlockingQueue<String>();
        var closed = new CountDownLatch(1);
        try {
            var session = client.connectAsync("ws://127.0.0.1:" + port + "/ws", headers, new StompSessionHandlerAdapter() {
                @Override public void handleTransportError(StompSession session, Throwable exception) { closed.countDown(); }
            }).get(5, TimeUnit.SECONDS);
            session.subscribe("/topic/rooms/1/messages", new StompFrameHandler() {
                @Override public Type getPayloadType(StompHeaders headers) { return Map.class; }
                @Override public void handleFrame(StompHeaders headers, Object payload) { received.add(((Map<?, ?>) payload).get("content").toString()); }
            });
            assertThat(subscriptions.events.poll(3, TimeUnit.SECONDS)).isNotNull();
            String content = "Realtime " + UUID.randomUUID();
            var sent = http.exchange("/api/study/messages", HttpMethod.POST,
                    new HttpEntity<>(Map.of("content", content), restHeaders), String.class);
            assertThat(sent.getStatusCode()).withFailMessage("Send response: %s %s", sent.getStatusCode(), sent.getBody()).isEqualTo(HttpStatus.CREATED);
            assertThat(received.poll(3, TimeUnit.SECONDS)).contains(content);
            http.exchange("/api/auth/logout", HttpMethod.POST, new HttpEntity<>(restHeaders), String.class);
            assertThat(closed.await(3, TimeUnit.SECONDS)).isTrue();
            assertThat(http.exchange("/api/study/messages", HttpMethod.GET, new HttpEntity<>(headers), String.class).getStatusCode())
                    .isEqualTo(HttpStatus.UNAUTHORIZED);
        } finally { client.stop(); }
    }

    @Test
    void joinedStudentsCanSubscribeToAnyRoomTopic() throws Exception {
        subscriptions.events.clear();
        var alice = registerTab(new HttpHeaders(), UUID.randomUUID().toString());
        String name = "动态房间-" + UUID.randomUUID();
        var created = http.exchange("/api/study/rooms", HttpMethod.POST,
                new HttpEntity<>(Map.of("name", name), alice), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        long roomId = ((Number) created.getBody().get("id")).longValue();

        try (var socket = new RealtimeClient(alice, "/topic/rooms/" + roomId + "/messages")) {
            String content = "动态消息-" + UUID.randomUUID();
            var sent = http.exchange("/api/study/rooms/" + roomId + "/messages", HttpMethod.POST,
                    new HttpEntity<>(Map.of("content", content), alice), Map.class);
            assertThat(sent.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            var message = socket.messages.poll(3, TimeUnit.SECONDS);
            assertThat(message).isNotNull();
            assertThat(message.get("content")).isEqualTo(content);
        }
    }

    @Test
    void leavingRoomStopsDeliveryToTheExistingTopicSubscription() throws Exception {
        subscriptions.events.clear();
        var alice = registerTab(new HttpHeaders(), UUID.randomUUID().toString());
        var bob = registerTab(new HttpHeaders(), UUID.randomUUID().toString());
        String name = "退出测试房间-" + UUID.randomUUID();
        var created = http.exchange("/api/study/rooms", HttpMethod.POST,
                new HttpEntity<>(Map.of("name", name), alice), Map.class);
        long roomId = ((Number) created.getBody().get("id")).longValue();
        var joined = http.exchange("/api/study/rooms/" + roomId + "/join", HttpMethod.POST,
                new HttpEntity<>(bob), Map.class);
        assertThat(joined.getStatusCode()).isEqualTo(HttpStatus.OK);
        String topic = "/topic/rooms/" + roomId + "/messages";

        try (var aliceSocket = new RealtimeClient(alice, topic);
             var bobSocket = new RealtimeClient(bob, topic)) {
            String beforeLeave = "退出前-" + UUID.randomUUID();
            var first = http.exchange("/api/study/rooms/" + roomId + "/messages", HttpMethod.POST,
                    new HttpEntity<>(Map.of("content", beforeLeave), bob), Map.class);
            assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            assertThat(aliceSocket.messages.poll(3, TimeUnit.SECONDS).get("content")).isEqualTo(beforeLeave);
            assertThat(bobSocket.messages.poll(3, TimeUnit.SECONDS).get("content")).isEqualTo(beforeLeave);

            var left = http.exchange("/api/study/rooms/" + roomId + "/join", HttpMethod.DELETE,
                    new HttpEntity<>(alice), Map.class);
            assertThat(left.getStatusCode()).isEqualTo(HttpStatus.OK);
            String afterLeave = "退出后-" + UUID.randomUUID();
            var second = http.exchange("/api/study/rooms/" + roomId + "/messages", HttpMethod.POST,
                    new HttpEntity<>(Map.of("content", afterLeave), bob), Map.class);
            assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            assertThat(bobSocket.messages.poll(3, TimeUnit.SECONDS).get("content")).isEqualTo(afterLeave);
            assertThat(aliceSocket.messages.poll(1, TimeUnit.SECONDS)).isNull();
        }
    }

    WebSocketHttpHeaders register() {
        var response = http.postForEntity("/api/auth/register", Map.of("username", "ws-" + UUID.randomUUID(),
                "password", "password123", "nickname", "Student"), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        var headers = new WebSocketHttpHeaders();
        headers.add(HttpHeaders.COOKIE, response.getHeaders().getFirst(HttpHeaders.SET_COOKIE).split(";")[0]);
        return headers;
    }

    static class Subscriptions {
        final BlockingQueue<SessionSubscribeEvent> events = new LinkedBlockingQueue<>();
        @EventListener public void subscribed(SessionSubscribeEvent event) { events.add(event); }
    }
    static class Sessions implements HttpSessionListener {
        final BlockingQueue<HttpSession> created = new LinkedBlockingQueue<>();
        @Override public void sessionCreated(HttpSessionEvent event) { created.add(event.getSession()); }
    }
    @TestConfiguration static class Config {
        @Bean Subscriptions subscriptions() { return new Subscriptions(); }
        @Bean Sessions sessions() { return new Sessions(); }
        @Bean ServletListenerRegistrationBean<Sessions> sessionListener(Sessions sessions) {
            return new ServletListenerRegistrationBean<>(sessions);
        }
    }
}
