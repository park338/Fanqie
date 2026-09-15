package cn.fanqie.pomodoro.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity @Table(name = "private_messages")
public class PrivateMessageEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "conversation_id", nullable = false) private PrivateConversationEntity conversation;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "sender_id", nullable = false) private UserEntity sender;
    @Column(nullable = false, length = 500) private String content;
    @Column(nullable = false, length = 16) private String messageType;
    @Column(nullable = false) private LocalDateTime createdAt;
    public Long getId() { return id; }
    public PrivateConversationEntity getConversation() { return conversation; }
    public void setConversation(PrivateConversationEntity conversation) { this.conversation = conversation; }
    public UserEntity getSender() { return sender; }
    public void setSender(UserEntity sender) { this.sender = sender; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getMessageType() { return messageType; }
    public void setMessageType(String messageType) { this.messageType = messageType; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
