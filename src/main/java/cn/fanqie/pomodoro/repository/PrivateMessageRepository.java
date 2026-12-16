package cn.fanqie.pomodoro.repository;

import cn.fanqie.pomodoro.entity.PrivateMessageEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PrivateMessageRepository extends JpaRepository<PrivateMessageEntity, Long> {
    List<PrivateMessageEntity> findTop50ByConversationIdOrderByCreatedAtDesc(Long conversationId);

    boolean existsBySenderId(Long senderId);
}
