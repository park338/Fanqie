package cn.fanqie.pomodoro.repository;
import cn.fanqie.pomodoro.entity.PrivateConversationMemberEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
public interface PrivateConversationMemberRepository extends JpaRepository<PrivateConversationMemberEntity, Long> {
    Optional<PrivateConversationMemberEntity> findByConversationIdAndUserId(Long conversationId, Long userId);
    List<PrivateConversationMemberEntity> findByConversationId(Long conversationId);
    List<PrivateConversationMemberEntity> findByUserIdOrderByConversationIdDesc(Long userId);

    @org.springframework.data.jpa.repository.Query("""
            select m.conversation from PrivateConversationMemberEntity m
            where m.user.id = :userId and exists (
              select p.id from PrivateConversationMemberEntity p
              where p.conversation.id = m.conversation.id and p.user.id = :peerId)
            """)
    Optional<cn.fanqie.pomodoro.entity.PrivateConversationEntity> findBetween(Long userId, Long peerId);
}
