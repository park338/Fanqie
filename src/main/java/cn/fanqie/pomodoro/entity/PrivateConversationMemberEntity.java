package cn.fanqie.pomodoro.entity;

import jakarta.persistence.*;

@Entity @Table(name = "private_conversation_members")
public class PrivateConversationMemberEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "conversation_id", nullable = false) private PrivateConversationEntity conversation;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "user_id", nullable = false) private UserEntity user;
    public Long getId() { return id; }
    public PrivateConversationEntity getConversation() { return conversation; }
    public void setConversation(PrivateConversationEntity conversation) { this.conversation = conversation; }
    public UserEntity getUser() { return user; }
    public void setUser(UserEntity user) { this.user = user; }
}
