package cn.fanqie.pomodoro.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity @Table(name = "private_conversations")
public class PrivateConversationEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private LocalDateTime createdAt;
    public Long getId() { return id; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
