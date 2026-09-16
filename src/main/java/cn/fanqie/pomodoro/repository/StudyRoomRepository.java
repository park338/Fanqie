package cn.fanqie.pomodoro.repository;
import cn.fanqie.pomodoro.entity.StudyRoomEntity;
import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
public interface StudyRoomRepository extends JpaRepository<StudyRoomEntity, Long> {
    Optional<StudyRoomEntity> findByRoomKey(String roomKey);
    List<StudyRoomEntity> findAllByOrderByCreatedAtDesc();
}
