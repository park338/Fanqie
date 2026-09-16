package cn.fanqie.pomodoro.repository;
import cn.fanqie.pomodoro.entity.StudyRoomMemberEntity;
import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
public interface StudyRoomMemberRepository extends JpaRepository<StudyRoomMemberEntity, Long> {
    Optional<StudyRoomMemberEntity> findByRoomIdAndUserId(Long roomId, Long userId);
    List<StudyRoomMemberEntity> findByRoomId(Long roomId);
    List<StudyRoomMemberEntity> findByUserId(Long userId);
    long countByRoomId(Long roomId);
}
