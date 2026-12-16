package cn.fanqie.pomodoro.repository;

import cn.fanqie.pomodoro.entity.ChatMessageEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatMessageRepository extends JpaRepository<ChatMessageEntity, Long> {
    List<ChatMessageEntity> findTop50ByRoomIdOrderByCreatedAtDesc(Long roomId);

    boolean existsBySenderId(Long senderId);
}
