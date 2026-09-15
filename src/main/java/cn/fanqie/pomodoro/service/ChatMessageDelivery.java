package cn.fanqie.pomodoro.service;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class ChatMessageDelivery {
    private final SimpMessagingTemplate messaging;
    public ChatMessageDelivery(SimpMessagingTemplate messaging) { this.messaging = messaging; }

    @TransactionalEventListener
    public void committed(ChatMessagePublished event) {
        if (event.roomId() != null) {
            messaging.convertAndSend("/topic/rooms/" + event.roomId() + "/messages", event.message());
        } else {
            event.recipients().forEach(id -> messaging.convertAndSendToUser(id.toString(), "/queue/private-messages", event.message()));
        }
    }
}
