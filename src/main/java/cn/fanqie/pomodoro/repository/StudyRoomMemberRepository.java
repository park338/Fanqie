package cn.fanqie.pomodoro.repository;
import cn.fanqie.pomodoro.entity.StudyRoomMemberEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
public interface StudyRoomMemberRepository extends JpaRepository<StudyRoomMemberEntity, Long> {
    Optional<StudyRoomMemberEntity> findByRoomIdAndUserId(Long roomId, Long userId);
}
