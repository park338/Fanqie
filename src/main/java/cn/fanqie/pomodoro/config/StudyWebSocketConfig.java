package cn.fanqie.pomodoro.config;

import cn.fanqie.pomodoro.service.AuthService;
import cn.fanqie.pomodoro.service.LoginSessions;
import cn.fanqie.pomodoro.service.StudyConnections;
import jakarta.servlet.http.HttpSession;
import java.util.Map;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.*;
import org.springframework.messaging.*;
import org.springframework.messaging.simp.config.*;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.messaging.support.*;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;
import org.springframework.web.socket.server.HandshakeInterceptor;

@Configuration
@EnableWebSocketMessageBroker
@EnableScheduling
public class StudyWebSocketConfig implements WebSocketMessageBrokerConfigurer {
    private final StudyConnections connections;
    private final AuthService auth;
    public StudyWebSocketConfig(StudyConnections connections, AuthService auth) { this.connections = connections; this.auth = auth; }

    @Override public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic", "/queue");
        registry.setUserDestinationPrefix("/user");
        registry.setApplicationDestinationPrefixes("/app");
        registry.setPreservePublishOrder(true);
    }

    @Override public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").addInterceptors(new HandshakeInterceptor() {
            @Override public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                    WebSocketHandler handler, Map<String, Object> attributes) {
                if (!(request instanceof ServletServerHttpRequest servlet) || request.getPrincipal() == null) return false;
                HttpSession session = servlet.getServletRequest().getSession(false);
                String tab = LoginSessions.tab(servlet.getServletRequest());
                if (!StudyConnections.valid(session, tab, request.getPrincipal().getName())) return false;
                attributes.put(StudyConnections.HTTP_SESSION, session);
                attributes.put(StudyConnections.TAB_ID, tab);
                return true;
            }
            @Override public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler handler, Exception ex) { }
        });
    }

    @Override public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override public Message<?> preSend(Message<?> message, MessageChannel channel) {
                var headers = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
                if (headers == null || headers.getCommand() == StompCommand.DISCONNECT) return message;
                var principal = headers.getUser();
                var attrs = headers.getSessionAttributes();
                if (principal == null || attrs == null || !StudyConnections.valid(
                        (HttpSession) attrs.get(StudyConnections.HTTP_SESSION),
                        (String) attrs.get(StudyConnections.TAB_ID), principal.getName())) {
                    throw new MessageDeliveryException("请先登录");
                }
                auth.require(Long.valueOf(principal.getName()));
                if (headers.getCommand() == StompCommand.SEND) throw new MessageDeliveryException("请通过消息接口发送");
                if (headers.getCommand() == StompCommand.SUBSCRIBE
                        && !"/topic/rooms/1/messages".equals(headers.getDestination())
                        && !"/user/queue/private-messages".equals(headers.getDestination())) {
                    throw new MessageDeliveryException("无权订阅该会话");
                }
                return message;
            }
        });
    }

    @Override public void configureClientOutboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override public Message<?> preSend(Message<?> message, MessageChannel channel) {
                var headers = StompHeaderAccessor.wrap(message);
                if (headers.getCommand() == StompCommand.MESSAGE && !connections.active(headers.getSessionId())) return null;
                return message;
            }
        });
    }

    @Override public void configureWebSocketTransport(WebSocketTransportRegistration registry) {
        registry.setMessageSizeLimit(8192).setSendBufferSizeLimit(65536).setSendTimeLimit(10000);
        registry.addDecoratorFactory(handler -> new WebSocketHandlerDecorator(handler) {
            @Override public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                connections.opened(session);
                super.afterConnectionEstablished(session);
            }
            @Override public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
                connections.closed(session.getId());
                super.afterConnectionClosed(session, status);
            }
        });
    }
}
